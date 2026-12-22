package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.SettingsDataStore
import com.example.model.AudioQualityTelemetry
import com.example.model.AudioTrack
import com.example.model.RepeatModeOption
import com.example.model.SpectrumFrame
import com.example.widget.NeonFallsWidgetProvider
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val qualityTelemetry: AudioQualityTelemetry = AudioQualityTelemetry(),
    val playbackError: String? = null
)

@OptIn(UnstableApi::class)
class PlayerEngineManager(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    val spectrumFlow: StateFlow<SpectrumFrame> = AudioDspBridge.spectrumProcessor.spectrumFlow

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null

    private var currentQueueInternal: List<AudioTrack> = emptyList()

    init {
        connectController()
        observeEqSettings()
    }

    private fun observeEqSettings() {
        scope.launch {
            settingsDataStore.settingsFlow.collect { prefs ->
                AudioDspBridge.eqProcessor.updateParameters(
                    isEnabled = prefs.eqEnabled,
                    gainsDb = prefs.eqBandsDb,
                    preampDb = prefs.eqPreampDb,
                    bassBoost = prefs.bassBoost,
                    stereoWidthAmount = prefs.stereoWidth
                )
            }
        }
    }

    fun connectController() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, NeonFallsPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    attachPlayerListener(controller)
                    startPositionTicker()
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun attachPlayerListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { it.copy(isPlaying = isPlaying, playbackError = null) }
                syncWidget()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val buffering = playbackState == Player.STATE_BUFFERING
                val duration = player.duration.takeIf { it > 0 } ?: _playbackState.value.currentTrack?.durationMs ?: 0L
                _playbackState.update {
                    it.copy(
                        isBuffering = buffering,
                        durationMs = duration
                    )
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                val track = currentQueueInternal.getOrNull(index)
                _playbackState.update {
                    it.copy(
                        currentTrack = track,
                        currentIndex = index,
                        positionMs = 0L,
                        durationMs = track?.durationMs ?: 0L,
                        playbackError = null
                    )
                }
                syncWidget()
            }

            override fun onTracksChanged(tracks: Tracks) {
                extractAudioQuality(tracks)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _playbackState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                val mapped = when (repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
                    Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
                    else -> RepeatModeOption.OFF
                }
                _playbackState.update { it.copy(repeatMode = mapped) }
            }

            override fun onPlayerError(error: PlaybackException) {
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        playbackError = "Não foi possível reproduzir esta faixa (${error.errorCodeName})."
                    )
                }
            }
        })
    }

    private fun extractAudioQuality(tracks: Tracks) {
        val current = _playbackState.value.currentTrack
        for (group in tracks.groups) {
            if (group.isSelected && group.length > 0) {
                val format = group.getTrackFormat(0)
                if (format.sampleMimeType?.startsWith("audio") == true) {
                    val mime = format.sampleMimeType.orEmpty().lowercase()
                    val codec = when {
                        mime.contains("flac") -> "FLAC LOSSLESS"
                        mime.contains("opus") -> "OPUS"
                        mime.contains("vorbis") -> "OGG VORBIS"
                        mime.contains("raw") || mime.contains("pcm") -> "PCM WAV"
                        mime.contains("alac") -> "ALAC LOSSLESS"
                        mime.contains("mp4a") || mime.contains("aac") -> "AAC-LC"
                        mime.contains("mpeg") -> "MP3"
                        else -> current?.formatLabel ?: "HI-RES"
                    }
                    val sampleRate = format.sampleRate.takeIf { it > 0 } ?: current?.sampleRateHz ?: 48000
                    val bitrateKbps = (format.bitrate.takeIf { it > 0 }?.div(1000)) ?: current?.bitrateKbps ?: 0
                    val channels = format.channelCount.takeIf { it > 0 } ?: 2
                    val lossless = mime.contains("flac") || mime.contains("alac") || mime.contains("pcm") || mime.contains("raw")
                    _playbackState.update {
                        it.copy(
                            qualityTelemetry = AudioQualityTelemetry(
                                codecLabel = codec,
                                sampleRateHz = sampleRate,
                                bitrateKbps = bitrateKbps,
                                channelCount = channels,
                                isLossless = lossless
                            )
                        )
                    }
                    return
                }
            }
        }
        if (current != null) {
            _playbackState.update {
                it.copy(
                    qualityTelemetry = AudioQualityTelemetry(
                        codecLabel = current.formatLabel,
                        sampleRateHz = current.sampleRateHz,
                        bitrateKbps = current.bitrateKbps,
                        isLossless = current.formatLabel in setOf("FLAC", "WAV", "ALAC")
                    )
                )
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                val player = mediaController
                if (player != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0 }
                        ?: _playbackState.value.currentTrack?.durationMs
                        ?: 0L
                    _playbackState.update {
                        if (it.positionMs != pos || it.durationMs != dur) {
                            it.copy(positionMs = pos, durationMs = dur)
                        } else {
                            it
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    fun playQueue(
        tracks: List<AudioTrack>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        shuffleEnabled: Boolean? = null
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val safePos = startPositionMs.coerceAtLeast(0L)
        currentQueueInternal = tracks
        val selectedTrack = tracks[safeIndex]

        _playbackState.update {
            it.copy(
                queue = tracks,
                currentIndex = safeIndex,
                currentTrack = selectedTrack,
                positionMs = safePos,
                durationMs = selectedTrack.durationMs,
                shuffleEnabled = shuffleEnabled ?: it.shuffleEnabled,
                playbackError = null
            )
        }

        val controller = mediaController
        if (controller != null) {
            val mediaItems = tracks.map { track -> track.toMediaItem() }
            if (shuffleEnabled != null) {
                controller.shuffleModeEnabled = shuffleEnabled
            }
            controller.setMediaItems(mediaItems, safeIndex, safePos)
            controller.prepare()
            controller.play()
        } else {
            connectController()
            scope.launch {
                delay(400)
                mediaController?.let { c ->
                    val mediaItems = tracks.map { track -> track.toMediaItem() }
                    if (shuffleEnabled != null) {
                        c.shuffleModeEnabled = shuffleEnabled
                    }
                    c.setMediaItems(mediaItems, safeIndex, safePos)
                    c.prepare()
                    c.play()
                }
            }
        }
        syncWidget()
    }

    fun updateTrackArtworkInQueue(trackId: String, newArtworkUri: String) {
        currentQueueInternal = currentQueueInternal.map {
            if (it.id == trackId) it.copy(artworkUri = newArtworkUri) else it
        }
        _playbackState.update { state ->
            val updatedCurrent = if (state.currentTrack?.id == trackId) {
                state.currentTrack.copy(artworkUri = newArtworkUri)
            } else {
                state.currentTrack
            }
            state.copy(
                queue = currentQueueInternal,
                currentTrack = updatedCurrent
            )
        }
        syncWidget()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && currentQueueInternal.isNotEmpty()) {
                controller.prepare()
            }
            controller.play()
        }
    }

    fun pauseIfPlaying() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _playbackState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (currentQueueInternal.isNotEmpty()) {
            controller.seekTo(0, 0L)
            controller.play()
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3500L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else if (currentQueueInternal.isNotEmpty()) {
            controller.seekTo(currentQueueInternal.lastIndex, 0L)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        if (index in currentQueueInternal.indices) {
            mediaController?.seekTo(index, 0L)
            mediaController?.play()
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun clearError() {
        _playbackState.update { it.copy(playbackError = null) }
    }

    fun syncWidget() {
        val state = _playbackState.value
        NeonFallsWidgetProvider.updateAllWidgets(
            context = context,
            title = state.currentTrack?.title,
            artist = state.currentTrack?.artist,
            artworkUri = state.currentTrack?.artworkUri,
            isPlaying = state.isPlaying
        )
    }

    private fun AudioTrack.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .apply {
                if (!artworkUri.isNullOrBlank()) {
                    setArtworkUri(Uri.parse(artworkUri))
                }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }
}
