package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.data.DownloadedSubtitle
import com.example.data.OnlineSubtitleOption
import com.example.data.SubtitleSearchResult
import com.example.model.VideoItem
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalNeonAccents
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

private enum class GestureHudType { NONE, BRIGHTNESS, VOLUME }

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    videos: List<VideoItem>,
    video: VideoItem,
    isInPipMode: Boolean,
    externalLocalSubtitle: DownloadedSubtitle?,
    onClearExternalLocalSubtitle: () -> Unit,
    onSelectVideo: (VideoItem) -> Unit,
    onClose: () -> Unit,
    onEnterPip: (width: Int, height: Int) -> Unit,
    onPlayInBackgroundAudio: (videos: List<VideoItem>, startIndex: Int, positionMs: Long, shuffle: Boolean) -> Unit,
    onSearchSubtitles: suspend (query: String, langFilter: String) -> SubtitleSearchResult,
    onDownloadSubtitle: suspend (OnlineSubtitleOption) -> Result<DownloadedSubtitle>,
    onPickLocalSubtitle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val accents = LocalNeonAccents.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val currentVideos by rememberUpdatedState(videos)
    val currentVideo by rememberUpdatedState(video)
    val currentIsInPip by rememberUpdatedState(isInPipMode)

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember(video.uri) { mutableLongStateOf(video.durationMs.coerceAtLeast(0L)) }
    var showControls by remember { mutableStateOf(true) }
    var errorMessage by remember(video.uri) { mutableStateOf<String?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var isLandscape by remember { mutableStateOf(false) }
    var isShuffleEnabled by remember { mutableStateOf(false) }
    var activeSubtitle by remember(video.uri) { mutableStateOf<DownloadedSubtitle?>(null) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var historyStack by remember { mutableStateOf<List<String>>(emptyList()) }

    val speedOptions = remember { listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f) }
    var speedIndex by remember { mutableIntStateOf(1) }

    // Brightness & Volume vertical gesture state
    var gestureHudType by remember { mutableStateOf(GestureHudType.NONE) }
    var gestureHudValue by remember { mutableFloatStateOf(0.5f) }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness
                ?.takeIf { it in 0.01f..1.0f } ?: 0.5f
        )
    }
    var volumeLevel by remember {
        mutableFloatStateOf(
            if (audioManager != null) {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()
            } else 0.5f
        )
    }

    val exoPlayer = remember {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    fun buildMediaItem(target: VideoItem, subtitle: DownloadedSubtitle?): MediaItem {
        val builder = MediaItem.Builder().setUri(target.uri)
        if (subtitle != null) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subtitle.localUri)
                .setMimeType(subtitle.mimeType)
                .setLanguage(subtitle.languageCode)
                .setLabel(subtitle.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    fun switchToNextVideo() {
        val list = currentVideos
        if (list.isEmpty()) return
        if (list.size == 1) {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
            return
        }
        val idx = list.indexOfFirst { it.id == currentVideo.id }.coerceAtLeast(0)
        val nextItem = if (isShuffleEnabled) {
            val candidates = list.filter { it.id != currentVideo.id }
            candidates[Random.nextInt(candidates.size)]
        } else {
            list[(idx + 1) % list.size]
        }
        historyStack = (historyStack + currentVideo.id).takeLast(30)
        onSelectVideo(nextItem)
    }

    fun switchToPreviousVideo() {
        val list = currentVideos
        if (list.isEmpty()) return
        if (list.size == 1) {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
            return
        }
        val fromHistory = historyStack.lastOrNull()?.let { lastId ->
            list.firstOrNull { it.id == lastId }
        }
        if (fromHistory != null) {
            historyStack = historyStack.dropLast(1)
            onSelectVideo(fromHistory)
        } else {
            val idx = list.indexOfFirst { it.id == currentVideo.id }.coerceAtLeast(0)
            val prevIdx = (idx - 1 + list.size) % list.size
            onSelectVideo(list[prevIdx])
        }
    }

    // Load video whenever URI changes
    LaunchedEffect(video.uri) {
        errorMessage = null
        isBuffering = true
        positionMs = 0L
        durationMs = video.durationMs.coerceAtLeast(0L)
        exoPlayer.setMediaItem(buildMediaItem(video, null))
        exoPlayer.setPlaybackSpeed(speedOptions[speedIndex])
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Apply locally picked subtitle file if received from Activity
    LaunchedEffect(externalLocalSubtitle) {
        val sub = externalLocalSubtitle ?: return@LaunchedEffect
        activeSubtitle = sub
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val shouldPlay = exoPlayer.playWhenReady
        exoPlayer.setMediaItem(buildMediaItem(currentVideo, sub), resumePos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = shouldPlay
        onClearExternalLocalSubtitle()
    }

    fun applySubtitleSelection(sub: DownloadedSubtitle?) {
        activeSubtitle = sub
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val shouldPlay = exoPlayer.playWhenReady
        exoPlayer.setMediaItem(buildMediaItem(currentVideo, sub), resumePos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = shouldPlay
    }

    val closeAndRestore: () -> Unit = {
        activity?.window?.attributes = activity?.window?.attributes?.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onClose()
    }

    BackHandler(enabled = !isInPipMode) { closeAndRestore() }

    // Follow Android PiP lifecycle: keep playing through ON_PAUSE (PiP visible), pause on ON_STOP (hidden/dismissed)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
                if (state == Player.STATE_ENDED && currentVideos.size > 1) {
                    switchToNextVideo()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorMessage = "Não foi possível reproduzir este vídeo (${error.errorCodeName})."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Live position ticker
    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            delay(250L)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(showControls, isPlaying, showSubtitleSheet, isInPipMode) {
        if (showControls && isPlaying && !showSubtitleSheet && !isInPipMode) {
            delay(3500L)
            showControls = false
        }
    }

    // Hide controls automatically when entering PiP
    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            showControls = false
            showSubtitleSheet = false
            gestureHudType = GestureHudType.NONE
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isInPipMode) {
                if (isInPipMode) return@pointerInput
                detectTapGestures(
                    onTap = { showControls = !showControls }
                )
            }
            .pointerInput(isInPipMode, audioManager) {
                if (isInPipMode) return@pointerInput
                var activeSide = GestureHudType.NONE
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        val isLeftHalf = offset.x < size.width / 2f
                        activeSide = if (isLeftHalf) {
                            GestureHudType.BRIGHTNESS
                        } else {
                            GestureHudType.VOLUME
                        }
                        if (activeSide == GestureHudType.VOLUME && audioManager != null) {
                            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()
                            gestureHudValue = volumeLevel
                        } else {
                            val currentBright = activity?.window?.attributes?.screenBrightness
                            if (currentBright != null && currentBright in 0.01f..1.0f) {
                                brightnessLevel = currentBright
                            }
                            gestureHudValue = brightnessLevel
                        }
                        gestureHudType = activeSide
                    },
                    onDragEnd = {
                        activeSide = GestureHudType.NONE
                        gestureHudType = GestureHudType.NONE
                    },
                    onDragCancel = {
                        activeSide = GestureHudType.NONE
                        gestureHudType = GestureHudType.NONE
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val sensitivityHeight = (size.height * 0.65f).coerceAtLeast(240f)
                        val delta = -dragAmount / sensitivityHeight
                        when (activeSide) {
                            GestureHudType.BRIGHTNESS -> {
                                brightnessLevel = (brightnessLevel + delta).coerceIn(0.02f, 1.0f)
                                gestureHudValue = brightnessLevel
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = brightnessLevel
                                    win.attributes = lp
                                }
                            }

                            GestureHudType.VOLUME -> {
                                volumeLevel = (volumeLevel + delta).coerceIn(0f, 1.0f)
                                gestureHudValue = volumeLevel
                                if (audioManager != null) {
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val targetVol = (volumeLevel * maxVol).roundToInt().coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                }
                            }

                            GestureHudType.NONE -> Unit
                        }
                    }
                )
            }
            .testTag("video_player_root")
    ) {
        // Hardware-Accelerated Media3 Video Surface (MP4 & MKV + Subtitles)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    subtitleView?.apply {
                        setStyle(
                            CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.argb(165, 0, 0, 0),
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                AndroidColor.BLACK,
                                null
                            )
                        )
                        setApplyEmbeddedStyles(false)
                        setApplyEmbeddedFontSizes(false)
                    }
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.player = exoPlayer
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        // Buffering or Error Center Indicator
        if (isBuffering && errorMessage == null && !isInPipMode) {
            CircularProgressIndicator(
                color = accents.glowPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (errorMessage != null && !isInPipMode) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, accents.glowPrimary),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Brightness / Volume Vertical Swipe HUD
        AnimatedVisibility(
            visible = gestureHudType != GestureHudType.NONE && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(
                    if (gestureHudType == GestureHudType.BRIGHTNESS) Alignment.CenterStart else Alignment.CenterEnd
                )
                .padding(horizontal = 28.dp)
        ) {
            GestureIndicatorPill(
                type = gestureHudType,
                level = gestureHudValue,
                accentColor = accents.glowPrimary
            )
        }

        // Minimalist Neon Controls Overlay (Hidden in PiP)
        AnimatedVisibility(
            visible = showControls && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.76f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.82f)
                            )
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    IconButton(
                        onClick = closeAndRestore,
                        modifier = Modifier.testTag("video_player_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Fechar vídeo",
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val infoText = buildString {
                            append(video.formatLabel)
                            video.resolutionLabel?.let { append(" • $it") }
                            if (activeSubtitle != null) append(" • CC")
                        }
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accents.glowPrimary
                        )
                    }

                    // Online Subtitles Button
                    IconButton(
                        onClick = { showSubtitleSheet = true },
                        modifier = Modifier.testTag("video_subtitles_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ClosedCaption,
                            contentDescription = "Legendas online",
                            tint = if (activeSubtitle != null) accents.glowPrimary else Color.White
                        )
                    }

                    // Pop-up / Picture-in-Picture Button
                    IconButton(
                        onClick = {
                            val w = exoPlayer.videoSize.width.takeIf { it > 0 } ?: video.width
                            val h = exoPlayer.videoSize.height.takeIf { it > 0 } ?: video.height
                            onEnterPip(w, h)
                        },
                        modifier = Modifier.testTag("video_pip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = "Vídeo em pop-up fora do app",
                            tint = Color.White
                        )
                    }

                    // Background Video Audio Playback Button
                    IconButton(
                        onClick = {
                            val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val idx = videos.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
                            val queue = if (videos.isNotEmpty()) videos else listOf(video)
                            exoPlayer.pause()
                            activity?.window?.attributes = activity?.window?.attributes?.apply {
                                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            }
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            onPlayInBackgroundAudio(queue, idx, resumePos, isShuffleEnabled)
                        },
                        modifier = Modifier.testTag("video_background_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = "Reproduzir áudio do vídeo em segundo plano",
                            tint = Color.White
                        )
                    }

                    // Screen Orientation Toggle
                    IconButton(
                        onClick = {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            }
                        },
                        modifier = Modifier.testTag("video_rotate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScreenRotation,
                            contentDescription = "Girar tela",
                            tint = Color.White
                        )
                    }
                }

                // Center Transport Controls (Previous, -10s, Play/Pause, +10s, Next)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    IconButton(
                        onClick = { switchToPreviousVideo() },
                        modifier = Modifier.testTag("video_previous_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Vídeo anterior",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                        },
                        modifier = Modifier.testTag("video_rewind_10")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = "Voltar 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Surface(
                        onClick = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        shape = CircleShape,
                        color = accents.glowPrimary,
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("video_play_pause")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar vídeo" else "Reproduzir vídeo",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val maxPos = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxPos))
                        },
                        modifier = Modifier.testTag("video_forward_10")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward10,
                            contentDescription = "Avançar 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    IconButton(
                        onClick = { switchToNextVideo() },
                        modifier = Modifier.testTag("video_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Próximo vídeo",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom Seekbar + Minimalist Utility Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    var isDragging by remember { mutableStateOf(false) }
                    var dragFraction by remember { mutableFloatStateOf(0f) }
                    val fraction = if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Slider(
                        value = if (isDragging) dragFraction else fraction,
                        onValueChange = {
                            isDragging = true
                            dragFraction = it
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) {
                                exoPlayer.seekTo((dragFraction * durationMs).toLong())
                            }
                            isDragging = false
                        },
                        enabled = durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = accents.glowPrimary,
                            activeTrackColor = accents.glowPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_seekbar")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val shownPos = if (isDragging && durationMs > 0L) {
                            (dragFraction * durationMs).toLong()
                        } else positionMs
                        Text(
                            text = "${formatDurationMs(shownPos)} / ${formatDurationMs(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Shuffle Videos Toggle
                            IconButton(
                                onClick = { isShuffleEnabled = !isShuffleEnabled },
                                modifier = Modifier.testTag("video_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shuffle,
                                    contentDescription = if (isShuffleEnabled) "Desativar vídeo aleatório" else "Ativar vídeo aleatório",
                                    tint = if (isShuffleEnabled) accents.glowPrimary else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Playback Speed Toggle
                            Surface(
                                onClick = {
                                    speedIndex = (speedIndex + 1) % speedOptions.size
                                    exoPlayer.setPlaybackSpeed(speedOptions[speedIndex])
                                },
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.testTag("video_speed_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Speed,
                                        contentDescription = "Velocidade de reprodução",
                                        tint = accents.glowPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${speedOptions[speedIndex]}x",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }

                            // Aspect Ratio Toggle
                            IconButton(
                                onClick = {
                                    resizeMode = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                },
                                modifier = Modifier.testTag("video_aspect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AspectRatio,
                                    contentDescription = "Alternar proporção da tela",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubtitleSheet && !isInPipMode) {
        VideoSubtitleSheet(
            videoFileName = video.title,
            activeSubtitle = activeSubtitle,
            onDismiss = { showSubtitleSheet = false },
            onSearchSubtitles = onSearchSubtitles,
            onDownloadSubtitle = onDownloadSubtitle,
            onSubtitleApplied = { sub -> applySubtitleSelection(sub) },
            onDisableSubtitle = { applySubtitleSelection(null) },
            onPickLocalSubtitle = onPickLocalSubtitle
        )
    }
}

@Composable
private fun GestureIndicatorPill(
    type: GestureHudType,
    level: Float,
    accentColor: Color
) {
    val clamped = level.coerceIn(0f, 1f)
    val percent = (clamped * 100f).roundToInt()
    val icon = when (type) {
        GestureHudType.BRIGHTNESS -> if (clamped < 0.35f) Icons.Filled.BrightnessLow else Icons.Filled.BrightnessHigh
        GestureHudType.VOLUME -> if (percent == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
        GestureHudType.NONE -> Icons.Filled.BrightnessHigh
    }
    val label = if (type == GestureHudType.BRIGHTNESS) "Brilho" else "Volume"

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Black.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = Modifier.testTag(
            if (type == GestureHudType.BRIGHTNESS) "video_brightness_hud" else "video_volume_hud"
        )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(104.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.2f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(clamped)
                        .clip(RoundedCornerShape(50))
                        .background(accentColor)
                )
            }
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}
