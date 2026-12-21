package com.example.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.widget.NeonFallsWidgetProvider

/**
 * Shared holder so the app UI and PlaybackService communicate directly with the live
 * 10-band EQ DSP and real-time FFT Spectrum processors with zero latency.
 */
@OptIn(UnstableApi::class)
object AudioDspBridge {
    val eqProcessor = TenBandEqAudioProcessor()
    val spectrumProcessor = SpectrumAudioProcessor()
}

/**
 * Background Media3 MediaSessionService powering notification bar playback controls,
 * lock screen controls, Bluetooth/headset media buttons, and high-res ExoPlayer audio decoding.
 */
@OptIn(UnstableApi::class)
class NeonFallsPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null

    override fun onCreate() {
        super.onCreate()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(
                        arrayOf(
                            AudioDspBridge.eqProcessor,
                            AudioDspBridge.spectrumProcessor
                        )
                    )
                    .setEnableFloatOutput(false) // Keep 16-bit PCM path for universal DSP compatibility
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    AudioDspBridge.spectrumProcessor.resetVisuals()
                }
                NeonFallsWidgetProvider.updateAllWidgets(
                    context = applicationContext,
                    title = player.mediaMetadata.title?.toString(),
                    artist = player.mediaMetadata.artist?.toString(),
                    artworkUri = player.mediaMetadata.artworkUri?.toString(),
                    isPlaying = isPlaying
                )
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val meta = mediaItem?.mediaMetadata
                NeonFallsWidgetProvider.updateAllWidgets(
                    context = applicationContext,
                    title = meta?.title?.toString(),
                    artist = meta?.artist?.toString(),
                    artworkUri = meta?.artworkUri?.toString(),
                    isPlaying = player.isPlaying
                )
            }
        })

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        exoPlayer = player
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        AudioDspBridge.spectrumProcessor.resetVisuals()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        super.onDestroy()
    }
}
