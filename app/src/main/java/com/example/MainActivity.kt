package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.example.data.DownloadedSubtitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.AudioTrack
import com.example.model.VideoItem
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.LocalNeonAccents
import com.example.ui.theme.NeonFallsTheme
import com.example.viewmodel.MusicPlayerViewModel

private const val ROUTE_LIBRARY = "library"
private const val ROUTE_PLAYLISTS = "playlists"
private const val ROUTE_EQUALIZER = "equalizer"
private const val ROUTE_SETTINGS = "settings"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val APP_DESTINATIONS = listOf(
    NavDestination(ROUTE_LIBRARY, "Biblioteca", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavDestination(ROUTE_PLAYLISTS, "Playlists", Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic),
    NavDestination(ROUTE_EQUALIZER, "Equalizador", Icons.Filled.Equalizer, Icons.Outlined.Equalizer),
    NavDestination(ROUTE_SETTINGS, "Ajustes", Icons.Filled.Settings, Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {

    private val viewModel: MusicPlayerViewModel by viewModels()
    private val _isInPipMode = MutableStateFlow(false)
    private val isInPipMode = _isInPipMode.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingAudioIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val pipActive by isInPipMode.collectAsStateWithLifecycle()
            NeonFallsTheme(
                palette = settings.themePalette,
                appearanceMode = settings.appearanceMode
            ) {
                NeonFallsRootApp(
                    viewModel = viewModel,
                    isInPipMode = pipActive,
                    onRequestEnterPip = { width, height -> enterVideoPipMode(width, height) }
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _isInPipMode.value = isInPictureInPictureMode
    }

    private fun enterVideoPipMode(videoWidth: Int, videoHeight: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val rawRatio = if (videoWidth > 0 && videoHeight > 0) {
                videoWidth.toFloat() / videoHeight.toFloat()
            } else {
                16f / 9f
            }
            // Android requires aspect ratio between 1:2.39 and 2.39:1
            val clampedRatio = rawRatio.coerceIn(0.45f, 2.35f)
            val rational = Rational((clampedRatio * 1000).toInt(), 1000)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(rational)
                .build()
            runCatching {
                enterPictureInPictureMode(params)
            }.onFailure {
                viewModel.showUserMessage("Não foi possível ativar o vídeo em pop-up neste momento.")
            }
        } else {
            viewModel.showUserMessage("O modo pop-up (Picture-in-Picture) requer Android 8.0 ou superior.")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingAudioIntent(intent)
    }

    private fun handleIncomingAudioIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            val mime = intent.type?.lowercase().orEmpty()
            val pathLower = uri.toString().lowercase()
            val isVideo = mime.startsWith("video/") || pathLower.endsWith(".mp4") || pathLower.endsWith(".mkv")
            if (isVideo) {
                viewModel.importVideoUris(listOf(uri))
            } else {
                viewModel.importLocalAudioUris(listOf(uri), autoPlayFirst = true)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NeonFallsRootApp(
    viewModel: MusicPlayerViewModel,
    isInPipMode: Boolean,
    onRequestEnterPip: (width: Int, height: Int) -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_LIBRARY

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val spectrum by viewModel.spectrumFrame.collectAsStateWithLifecycle()
    val localTracks by viewModel.allLocalTracks.collectAsStateWithLifecycle()
    val externalTracks by viewModel.externalTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val eqPresets by viewModel.allEqPresets.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningLibrary.collectAsStateWithLifecycle()
    val isBusyImport by viewModel.isBusyImport.collectAsStateWithLifecycle()
    val uiMessage by viewModel.uiMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showNowPlaying by remember { mutableStateOf(false) }
    var activeVideo by remember { mutableStateOf<VideoItem?>(null) }
    var pendingLocalSubtitle by remember { mutableStateOf<DownloadedSubtitle?>(null) }
    var trackPendingPlaylistAdd by remember { mutableStateOf<AudioTrack?>(null) }

    val audioPermissionName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermissionName) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.scanLocalMediaLibrary()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importLocalAudioUris(uris, autoPlayFirst = playbackState.currentTrack == null)
        }
    }

    val importVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importVideoUris(uris)
        }
    }

    val importPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importLocalPlaylistFile(it) }
    }

    val importLrcLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.attachLocalLrcFile(it) }
    }

    val importLocalSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            pendingLocalSubtitle = viewModel.buildLocalSubtitleFromUri(it)
            viewModel.showUserMessage("Legenda local carregada.")
        }
    }

    LaunchedEffect(Unit) {
        if (hasAudioPermission) {
            viewModel.scanLocalMediaLibrary()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(uiMessage) {
        uiMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeUiMessage()
        }
    }

    LaunchedEffect(playbackState.playbackError) {
        playbackState.playbackError?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearPlaybackError()
        }
    }

    val accents = LocalNeonAccents.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useNavigationRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (playbackState.currentTrack != null) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                spectrum = spectrum,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onTogglePlayPause = { viewModel.togglePlayPause() },
                                onSkipNext = { viewModel.skipNext() }
                            )
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            APP_DESTINATIONS.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(ROUTE_LIBRARY) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = accents.glowPrimary,
                                        selectedTextColor = accents.glowPrimary,
                                        indicatorColor = accents.glowPrimary.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        APP_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ROUTE_LIBRARY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = accents.glowPrimary,
                                    selectedTextColor = accents.glowPrimary,
                                    indicatorColor = accents.glowPrimary.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_LIBRARY,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(
                                localTracks = localTracks,
                                externalTracks = externalTracks,
                                videos = videos,
                                playbackState = playbackState,
                                hasAudioPermission = hasAudioPermission,
                                isScanning = isScanning,
                                onRequestAudioPermission = {
                                    audioPermissionLauncher.launch(audioPermissionName)
                                },
                                onRescanDevice = {
                                    if (hasAudioPermission) {
                                        viewModel.scanLocalMediaLibrary()
                                    } else {
                                        audioPermissionLauncher.launch(audioPermissionName)
                                    }
                                },
                                onImportAudioFiles = {
                                    importAudioLauncher.launch(arrayOf("audio/*", "application/ogg"))
                                },
                                onImportVideoFiles = {
                                    importVideoLauncher.launch(arrayOf("video/mp4", "video/x-matroska", "video/*"))
                                },
                                onPlayTrack = { list, index ->
                                    viewModel.playTrackList(list, index)
                                    showNowPlaying = true
                                },
                                onAddToPlaylist = { trackPendingPlaylistAdd = it },
                                onPlayVideo = { video ->
                                    viewModel.pauseAudioForVideo()
                                    showNowPlaying = false
                                    activeVideo = video
                                },
                                onDeleteVideo = { viewModel.deleteVideo(it) }
                            )
                        }

                        composable(ROUTE_PLAYLISTS) {
                            PlaylistsScreen(
                                playlists = playlists,
                                curatedExternalPlaylists = viewModel.curatedExternalPlaylists,
                                playbackState = playbackState,
                                isBusyImport = isBusyImport,
                                observePlaylistTracks = { id -> viewModel.observeTracksInPlaylist(id) },
                                onCreateLocalPlaylist = { name, desc ->
                                    viewModel.createLocalPlaylist(name, desc)
                                },
                                onImportExternalUrl = { url, name ->
                                    viewModel.importExternalPlaylistUrl(url, name)
                                },
                                onImportLocalPlaylistFile = {
                                    importPlaylistLauncher.launch(arrayOf("*/*"))
                                },
                                onImportCuratedExternal = { curated ->
                                    viewModel.importCuratedExternalPlaylist(curated, playImmediately = true)
                                    showNowPlaying = true
                                },
                                onPlayPlaylist = { id ->
                                    viewModel.playPlaylist(id)
                                    showNowPlaying = true
                                },
                                onPlayTrackList = { list, idx ->
                                    viewModel.playTrackList(list, idx)
                                    showNowPlaying = true
                                },
                                onRefreshExternalPlaylist = { viewModel.refreshExternalPlaylist(it) },
                                onDeletePlaylist = { viewModel.deletePlaylist(it) },
                                onAddTrackToPlaylist = { trackPendingPlaylistAdd = it }
                            )
                        }

                        composable(ROUTE_EQUALIZER) {
                            EqualizerScreen(
                                settings = settings,
                                presets = eqPresets,
                                onToggleEq = { viewModel.toggleEqEnabled(it) },
                                onUpdateBand = { band, gain -> viewModel.updateEqBand(band, gain) },
                                onUpdateDsp = { preamp, bass, width ->
                                    viewModel.updateDspEnhancements(preamp, bass, width)
                                },
                                onApplyPreset = { viewModel.applyEqPreset(it) },
                                onSaveCustomPreset = { viewModel.saveCustomEqPreset(it) },
                                onDeleteCustomPreset = { viewModel.deleteCustomEqPreset(it) }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                onSelectPalette = { viewModel.setThemePalette(it) },
                                onSelectAppearance = { viewModel.setAppearanceMode(it) },
                                onToggleGapless = { viewModel.setGaplessPlayback(it) },
                                onToggleHighResArtwork = { viewModel.setHighResArtworkAutoFetch(it) },
                                onToggleAutoLyrics = { viewModel.setAutoFetchLyrics(it) }
                            )
                        }
                    }

                    if (useNavigationRail && playbackState.currentTrack != null) {
                        MiniPlayerBar(
                            playbackState = playbackState,
                            spectrum = spectrum,
                            onOpenNowPlaying = { showNowPlaying = true },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onSkipNext = { viewModel.skipNext() },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        )
                    }
                }
            }
        }

        // Full-Screen Immersive Now Playing Overlay
        AnimatedVisibility(
            visible = showNowPlaying,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            NowPlayingScreen(
                playbackState = playbackState,
                spectrum = spectrum,
                visualizerStyle = settings.visualizerStyle,
                lyricsState = lyricsState,
                isFavorite = playbackState.currentTrack?.id?.let { favoriteIds.contains(it) } == true,
                onClose = { showNowPlaying = false },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onSkipNext = { viewModel.skipNext() },
                onSkipPrevious = { viewModel.skipPrevious() },
                onSeekTo = { viewModel.seekTo(it) },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onCycleRepeat = { viewModel.cycleRepeatMode() },
                onToggleFavorite = {
                    playbackState.currentTrack?.id?.let { viewModel.toggleFavorite(it) }
                },
                onCycleVisualizerStyle = { viewModel.cycleVisualizerStyle() },
                onOpenEqualizer = {
                    showNowPlaying = false
                    navController.navigate(ROUTE_EQUALIZER) {
                        popUpTo(ROUTE_LIBRARY) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onAddToPlaylist = { trackPendingPlaylistAdd = it },
                onJumpToQueueIndex = { viewModel.jumpToQueueIndex(it) },
                onImportLrcFile = { importLrcLauncher.launch(arrayOf("*/*")) },
                onSearchLyricsManual = { viewModel.searchLyricsManually(it) }
            )
        }

        // Full-Screen Minimalist MP4 / MKV Video Player Overlay
        val playingVideo = activeVideo
        if (playingVideo != null) {
            VideoPlayerScreen(
                videos = videos,
                video = playingVideo,
                isInPipMode = isInPipMode,
                externalLocalSubtitle = pendingLocalSubtitle,
                onClearExternalLocalSubtitle = { pendingLocalSubtitle = null },
                onSelectVideo = { nextVideo -> activeVideo = nextVideo },
                onClose = { activeVideo = null },
                onEnterPip = { w, h -> onRequestEnterPip(w, h) },
                onPlayInBackgroundAudio = { videoQueue, startIndex, posMs, shuffle ->
                    activeVideo = null
                    viewModel.playVideoQueueAsBackgroundAudio(
                        videos = videoQueue,
                        startIndex = startIndex,
                        startPositionMs = posMs,
                        shuffleEnabled = shuffle
                    )
                },
                onSearchSubtitles = { query, lang ->
                    viewModel.searchOnlineSubtitles(query, lang)
                },
                onDownloadSubtitle = { option ->
                    viewModel.downloadOnlineSubtitle(option)
                },
                onPickLocalSubtitle = {
                    importLocalSubtitleLauncher.launch(arrayOf("*/*"))
                }
            )
        }
    }

    // Add Track to Playlist Modal Sheet
    val pendingTrack = trackPendingPlaylistAdd
    if (pendingTrack != null) {
        ModalBottomSheet(
            onDismissRequest = { trackPendingPlaylistAdd = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Adicionar à Playlist",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${pendingTrack.title} — ${pendingTrack.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.glowPrimary
                )

                val localPlaylists = playlists.filter { !it.isExternal }
                if (localPlaylists.isEmpty()) {
                    Text(
                        text = "Crie uma playlist local na aba Playlists primeiro para adicionar faixas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(240.dp)
                    ) {
                        items(localPlaylists, key = { it.id }) { pl ->
                            Surface(
                                onClick = {
                                    viewModel.addTrackToPlaylist(pl.id, pendingTrack)
                                    trackPendingPlaylistAdd = null
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = pl.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${pl.trackCount} faixas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
