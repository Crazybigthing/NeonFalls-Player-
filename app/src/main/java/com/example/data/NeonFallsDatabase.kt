package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val isExternal: Boolean = false,
    val sourceUrl: String? = null,
    val coverUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId")]
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val playlistId: Long,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "Sem Gênero",
    val durationMs: Long,
    val uri: String,
    val artworkUri: String? = null,
    val mimeType: String = "audio/mpeg",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 44100,
    val isExternal: Boolean = false,
    val lrcContent: String? = null,
    val position: Int = 0
)

@Entity(tableName = "imported_tracks")
data class ImportedTrackEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "Sem Gênero",
    val durationMs: Long,
    val uri: String,
    val artworkUri: String? = null,
    val mimeType: String = "audio/mpeg",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 44100,
    val isExternal: Boolean = false,
    val lrcContent: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "eq_presets")
data class EqPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val gainsCsv: String, // 10 comma-separated dB floats
    val preampDb: Float = 0f,
    val bassBoost: Float = 0f,
    val stereoWidth: Float = 0f,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val trackId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "videos")
data class VideoItemEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val uri: String,
    val thumbnailUri: String? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "video/mp4",
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val description: String,
    val isExternal: Boolean,
    val sourceUrl: String?,
    val coverUri: String?,
    val createdAt: Long,
    val trackCount: Int
)

@Dao
interface NeonFallsDao {

    @Query(
        """
        SELECT p.*, COUNT(pt.rowId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.createdAt DESC
        """
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC, rowId ASC")
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC, rowId ASC")
    suspend fun getTracksForPlaylistOnce(playlistId: Long): List<PlaylistTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(track: PlaylistTrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(tracks: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE rowId = :rowId")
    suspend fun deletePlaylistTrack(rowId: Long)

    @Query("SELECT * FROM imported_tracks ORDER BY addedAt DESC")
    fun observeImportedTracks(): Flow<List<ImportedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportedTrack(track: ImportedTrackEntity)

    @Query("UPDATE imported_tracks SET lrcContent = :lrc WHERE trackId = :trackId")
    suspend fun updateImportedTrackLyrics(trackId: String, lrc: String)

    @Query("UPDATE playlist_tracks SET lrcContent = :lrc WHERE trackId = :trackId")
    suspend fun updatePlaylistTrackLyrics(trackId: String, lrc: String)

    @Query("SELECT * FROM eq_presets ORDER BY createdAt DESC")
    fun observeCustomEqPresets(): Flow<List<EqPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEqPreset(preset: EqPresetEntity): Long

    @Query("DELETE FROM eq_presets WHERE id = :presetId")
    suspend fun deleteEqPreset(presetId: Long)

    @Query("SELECT trackId FROM favorite_tracks")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(fav: FavoriteTrackEntity)

    @Query("DELETE FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: String)

    @Query("SELECT * FROM videos ORDER BY title COLLATE NOCASE ASC")
    fun observeVideos(): Flow<List<VideoItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoItemEntity)

    @Query("DELETE FROM videos WHERE videoId = :videoId")
    suspend fun deleteVideo(videoId: String)
}

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        ImportedTrackEntity::class,
        EqPresetEntity::class,
        FavoriteTrackEntity::class,
        VideoItemEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class NeonFallsDatabase : RoomDatabase() {
    abstract fun dao(): NeonFallsDao

    companion object {
        @Volatile
        private var INSTANCE: NeonFallsDatabase? = null

        fun getInstance(context: Context): NeonFallsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NeonFallsDatabase::class.java,
                    "neonfalls_player.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
