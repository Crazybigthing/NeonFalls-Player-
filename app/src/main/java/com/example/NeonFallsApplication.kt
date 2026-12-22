package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.NeonFallsDatabase
import com.example.data.SettingsDataStore
import com.example.data.ExternalPlaylistParser
import com.example.data.LocalMediaScanner
import com.example.data.LyricsRepository
import com.example.data.SubtitleRepository
import com.example.audio.PlayerEngineManager

class NeonFallsApplication : Application() {

    lateinit var database: NeonFallsDatabase
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var localMediaScanner: LocalMediaScanner
        private set
    lateinit var externalPlaylistParser: ExternalPlaylistParser
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set
    lateinit var subtitleRepository: SubtitleRepository
        private set
    lateinit var playerEngine: PlayerEngineManager
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        database = NeonFallsDatabase.getInstance(this)
        settingsDataStore = SettingsDataStore(this)
        localMediaScanner = LocalMediaScanner(this)
        externalPlaylistParser = ExternalPlaylistParser()
        lyricsRepository = LyricsRepository()
        subtitleRepository = SubtitleRepository(this)
        playerEngine = PlayerEngineManager(
            context = this,
            settingsDataStore = settingsDataStore
        )
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_PLAYBACK,
                getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_playback_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_PLAYBACK = "neonfalls_playback_channel"
    }
}
