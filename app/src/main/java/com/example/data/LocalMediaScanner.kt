package com.example.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.model.AudioTrack
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.Collator
import java.util.Locale

class LocalMediaScanner(private val context: Context) {

    companion object {
        private const val MIN_MUSIC_DURATION_MS = 25_000L

        // Folder / path / album / filename patterns belonging to messaging voice notes & non-music clips
        private val EXCLUDED_PATH_TOKENS = listOf(
            "whatsapp",
            "voice notes",
            "voice_notes",
            "voicenotes",
            "whatsapp audio",
            "whatsapp voice",
            "com.whatsapp",
            "telegram audio",
            "telegram voice",
            "call recording",
            "call_recording",
            "callrecordings",
            "gravacoes",
            "gravações",
            "recorder",
            "voice recorder",
            "voicerecorder",
            "soundrecorder",
            "/alarms",
            "/notifications",
            "/ringtones",
            "/status"
        )

        private val EXCLUDED_FILENAME_PREFIXES = listOf(
            "ptt-",
            "aud-",
            "wa0",
            "whatsapp",
            "call@",
            "rec_",
            "recording_"
        )
    }

    suspend fun scanDeviceAudio(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val result = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        // Preload legacy genre map on Android <= 10 (API < 30)
        val legacyGenreMap = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            loadLegacyGenreMap()
        } else {
            emptyMap()
        }

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        } else {
            @Suppress("DEPRECATION")
            projectionList.add(MediaStore.Audio.Media.DATA)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
        }

        // Strictly music only: exclude ringtones, alarms, notifications, and tiny voice clips
        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0")
            append(" AND ${MediaStore.Audio.Media.IS_ALARM} = 0")
            append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0")
            append(" AND ${MediaStore.Audio.Media.DURATION} >= $MIN_MUSIC_DURATION_MS")
        }

        runCatching {
            context.contentResolver.query(
                collection,
                projectionList.toTypedArray(),
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                }
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(displayNameCol).orEmpty()
                    val folderPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val rawAlbum = cursor.getString(albumCol).orEmpty()
                    val duration = cursor.getLong(durationCol).coerceAtLeast(0L)

                    // Filter out WhatsApp audio, voice notes, call recordings, and non-music clips
                    if (isExcludedNonMusicAudio(folderPath, displayName, rawTitle, rawAlbum)) {
                        continue
                    }

                    val title = rawTitle.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast(".").ifBlank { "Faixa sem título" }
                    val artist = cursor.getString(artistCol)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Artista desconhecido"
                    val album = rawAlbum
                        .takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Álbum desconhecido"
                    val albumId = cursor.getLong(albumIdCol)
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val dateAdded = cursor.getLong(dateCol)

                    val rawGenre = if (genreCol >= 0) {
                        cursor.getString(genreCol)
                    } else {
                        legacyGenreMap[id]
                    }
                    val genre = normalizeGenre(rawGenre)

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val artworkUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else null

                    result.add(
                        AudioTrack(
                            id = "local_$id",
                            title = title,
                            artist = artist,
                            album = album,
                            genre = genre,
                            durationMs = duration,
                            uri = contentUri.toString(),
                            artworkUri = artworkUri,
                            mimeType = mime,
                            isExternal = false,
                            dateAddedSec = dateAdded
                        )
                    )
                }
            }
        }

        val collator = Collator.getInstance(Locale("pt", "BR")).apply {
            strength = Collator.PRIMARY
        }
        result.sortedWith { a, b -> collator.compare(a.title, b.title) }
    }

    private fun isExcludedNonMusicAudio(
        path: String,
        displayName: String,
        title: String,
        album: String
    ): Boolean {
        val lowerPath = path.lowercase(Locale.ROOT)
        val lowerName = displayName.lowercase(Locale.ROOT)
        val lowerTitle = title.lowercase(Locale.ROOT)
        val lowerAlbum = album.lowercase(Locale.ROOT)

        if (EXCLUDED_PATH_TOKENS.any { token ->
                lowerPath.contains(token) || lowerAlbum.contains(token)
            }
        ) {
            return true
        }

        if (EXCLUDED_FILENAME_PREFIXES.any { prefix ->
                lowerName.startsWith(prefix) || lowerTitle.startsWith(prefix)
            }
        ) {
            return true
        }

        // WhatsApp voice notes are typically .opus inside WhatsApp folders or named PTT-YYYYMMDD-WAxxxx.opus
        if (lowerName.contains("-wa") && (lowerName.startsWith("ptt") || lowerName.startsWith("aud"))) {
            return true
        }

        return false
    }

    private fun loadLegacyGenreMap(): Map<Long, String> {
        val map = HashMap<Long, String>()
        runCatching {
            val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
            context.contentResolver.query(
                genresUri,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null
            )?.use { gCursor ->
                val gIdCol = gCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val gNameCol = gCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (gCursor.moveToNext()) {
                    val genreId = gCursor.getLong(gIdCol)
                    val genreName = gCursor.getString(gNameCol) ?: continue
                    if (genreName.isBlank()) continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    context.contentResolver.query(
                        membersUri,
                        arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                        null,
                        null,
                        null
                    )?.use { mCursor ->
                        val aIdCol = mCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                        while (mCursor.moveToNext()) {
                            map[mCursor.getLong(aIdCol)] = genreName
                        }
                    }
                }
            }
        }
        return map
    }

    private fun normalizeGenre(raw: String?): String {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isBlank() || cleaned == "<unknown>" || cleaned.equals("unknown", ignoreCase = true)) {
            return "Sem Gênero"
        }
        // Strip numeric ID3v1 tag wrapper like "(17)Rock" -> "Rock"
        val withoutId3Num = cleaned.replace(Regex("""^\(\d+\)\s*"""), "").trim()
        return withoutId3Num.ifBlank { "Sem Gênero" }
    }

    suspend fun extractMetadataFromUri(uri: Uri): AudioTrack = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Faixa importada"
        val cleanFileName = displayName.substringBeforeLast(".")
        val mimeType = context.contentResolver.getType(uri) ?: inferMimeFromName(displayName)

        var title = cleanFileName
        var artist = "Artista desconhecido"
        var album = "Importados Locais"
        var genre = "Sem Gênero"
        var durationMs = 0L
        var bitrateKbps = 0
        var sampleRateHz = 44100
        var cachedArtworkUri: String? = null

        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }?.let { album = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.let { genre = normalizeGenre(it) }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.let { bitrateKbps = it / 1000 }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull()?.let { sampleRateHz = it }
            }
            val embeddedArt = retriever.embeddedPicture
            if (embeddedArt != null && embeddedArt.isNotEmpty()) {
                cachedArtworkUri = saveHighResArtworkToCache(uri.toString(), embeddedArt)
            }
        }
        runCatching { retriever.release() }

        AudioTrack(
            id = "saf_${sha1Short(uri.toString())}",
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            durationMs = durationMs,
            uri = uri.toString(),
            artworkUri = cachedArtworkUri,
            mimeType = mimeType,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            isExternal = false,
            dateAddedSec = System.currentTimeMillis() / 1000L
        )
    }

    suspend fun extractVideoMetadataFromUri(uri: Uri): VideoItem? = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Vídeo"
        val lowerName = displayName.lowercase(Locale.ROOT)
        val rawMime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()

        val isMkv = lowerName.endsWith(".mkv") || rawMime.contains("matroska")
        val isMp4 = lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v") || rawMime == "video/mp4"
        if (!isMkv && !isMp4) {
            return@withContext null
        }

        val mimeType = if (isMkv) "video/x-matroska" else "video/mp4"
        val cleanTitle = displayName.substringBeforeLast(".").ifBlank { displayName }
        var durationMs = 0L
        var width = 0
        var height = 0
        var thumbUri: String? = null

        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it.coerceAtLeast(0L) }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.let { width = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.let { height = it }

            val sampleTimeUs = if (durationMs > 3000L) 1_500_000L else 0L
            val frame = retriever.getFrameAtTime(sampleTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (frame != null) {
                thumbUri = saveVideoThumbnailToCache(uri.toString(), frame)
                frame.recycle()
            }
        }
        runCatching { retriever.release() }

        VideoItem(
            id = "vid_${sha1Short(uri.toString())}",
            title = cleanTitle,
            uri = uri.toString(),
            thumbnailUri = thumbUri,
            durationMs = durationMs,
            width = width,
            height = height,
            mimeType = mimeType,
            addedAt = System.currentTimeMillis()
        )
    }

    private fun saveVideoThumbnailToCache(key: String, bitmap: Bitmap): String? {
        return runCatching {
            val dir = File(context.cacheDir, "video_thumbs").apply { mkdirs() }
            val file = File(dir, "thumb_${sha1Short(key)}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    suspend fun readTextFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    private fun saveHighResArtworkToCache(key: String, bytes: ByteArray): String? {
        return runCatching {
            val dir = File(context.cacheDir, "artwork_hires").apply { mkdirs() }
            val file = File(dir, "art_${sha1Short(key)}.jpg")
            FileOutputStream(file).use { it.write(bytes) }
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun inferMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".opus") -> "audio/opus"
            lower.endsWith(".m4a") || lower.endsWith(".aac") -> "audio/mp4"
            lower.endsWith(".alac") -> "audio/alac"
            lower.endsWith(".wma") -> "audio/x-ms-wma"
            lower.endsWith(".mka") -> "audio/x-matroska"
            else -> "audio/mpeg"
        }
    }

    private fun sha1Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
