package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.NeonFallsApplication
import com.example.R
import com.example.model.NeonThemePalette

class NeonFallsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as? NeonFallsApplication
        val state = app?.playerEngine?.playbackState?.value
        updateWidgetsInternal(
            context = context,
            appWidgetManager = appWidgetManager,
            appWidgetIds = appWidgetIds,
            title = state?.currentTrack?.title,
            artist = state?.currentTrack?.artist,
            artworkUri = state?.currentTrack?.artworkUri,
            isPlaying = state?.isPlaying == true,
            palette = currentCachedPalette
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as? NeonFallsApplication ?: return
        when (intent.action) {
            ACTION_PLAY_PAUSE -> app.playerEngine.togglePlayPause()
            ACTION_NEXT -> app.playerEngine.skipNext()
            ACTION_PREVIOUS -> app.playerEngine.skipPrevious()
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.example.widget.ACTION_PREVIOUS"

        @Volatile
        private var currentCachedPalette: NeonThemePalette = NeonThemePalette.PURPLE_NEON

        fun updateThemePalette(context: Context, palette: NeonThemePalette) {
            currentCachedPalette = palette
            val app = context.applicationContext as? NeonFallsApplication
            val state = app?.playerEngine?.playbackState?.value
            updateAllWidgets(
                context = context,
                title = state?.currentTrack?.title,
                artist = state?.currentTrack?.artist,
                artworkUri = state?.currentTrack?.artworkUri,
                isPlaying = state?.isPlaying == true
            )
        }

        fun updateAllWidgets(
            context: Context,
            title: String?,
            artist: String?,
            artworkUri: String?,
            isPlaying: Boolean
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, NeonFallsWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            updateWidgetsInternal(
                context = context,
                appWidgetManager = manager,
                appWidgetIds = ids,
                title = title,
                artist = artist,
                artworkUri = artworkUri,
                isPlaying = isPlaying,
                palette = currentCachedPalette
            )
        }

        private fun updateWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            title: String?,
            artist: String?,
            artworkUri: String?,
            isPlaying: Boolean,
            palette: NeonThemePalette
        ) {
            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_neonfalls_player)

                // Theme-aware neon border
                val bgRes = if (palette == NeonThemePalette.GREEN_NEON) {
                    R.drawable.bg_widget_green
                } else {
                    R.drawable.bg_widget_purple
                }
                views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

                views.setTextViewText(
                    R.id.widget_title,
                    title ?: context.getString(R.string.widget_no_track)
                )
                views.setTextViewText(
                    R.id.widget_artist,
                    artist ?: context.getString(R.string.widget_tap_to_open)
                )

                val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                views.setImageViewResource(R.id.widget_btn_play_pause, playPauseIcon)

                // Try loading local artwork bitmap safely, fallback to theme vinyl drawable
                val loadedBitmap = runCatching {
                    if (!artworkUri.isNullOrBlank() && artworkUri.startsWith("content://")) {
                        context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                            BitmapFactory.decodeStream(stream, null, opts)
                        }
                    } else null
                }.getOrNull()

                if (loadedBitmap != null) {
                    views.setImageViewBitmap(R.id.widget_artwork, loadedBitmap)
                } else {
                    val fallbackArt = if (palette == NeonThemePalette.GREEN_NEON) {
                        R.drawable.img_album_green_art_1797877103711
                    } else {
                        R.drawable.img_album_default_art_1797877083320
                    }
                    views.setImageViewResource(R.id.widget_artwork, fallbackArt)
                }

                // Open app on tap
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openPendingIntent = PendingIntent.getActivity(
                    context,
                    10,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

                views.setOnClickPendingIntent(
                    R.id.widget_btn_play_pause,
                    broadcastPendingIntent(context, ACTION_PLAY_PAUSE, 11)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_next,
                    broadcastPendingIntent(context, ACTION_NEXT, 12)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_prev,
                    broadcastPendingIntent(context, ACTION_PREVIOUS, 13)
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        private fun broadcastPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, NeonFallsWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
