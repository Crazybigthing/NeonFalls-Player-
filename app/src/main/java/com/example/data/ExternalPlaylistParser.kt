package com.example.data

import com.example.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ExternalPlaylistResult(
    val suggestedName: String,
    val sourceUrl: String,
    val tracks: List<AudioTrack>
)

data class CuratedExternalPlaylist(
    val name: String,
    val description: String,
    val genreTag: String,
    val qualityTag: String,
    val tracks: List<AudioTrack>
)

class ExternalPlaylistParser {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isValidExternalUrl(url: String): Boolean {
        val trimmed = url.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        val host = parsed.host?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        if (host == "localhost" || host == "127.0.0.1" || host == "0.0.0.0" || host.startsWith("169.254.")) {
            return false
        }
        return true
    }

    suspend fun fetchAndParseExternalUrl(
        rawUrl: String,
        customName: String? = null
    ): Result<ExternalPlaylistResult> = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!isValidExternalUrl(url)) {
            return@withContext Result.failure(
                IllegalArgumentException("URL inválida. Utilize um endereço http:// ou https:// válido.")
            )
        }

        val lower = url.lowercase()
        val isPlaylistFile = lower.endsWith(".m3u") ||
            lower.endsWith(".m3u8") ||
            lower.endsWith(".pls") ||
            lower.contains(".m3u?") ||
            lower.contains(".pls?")

        if (!isPlaylistFile) {
            // Direct audio stream / remote audio file URL (MP3, FLAC, OGG, AAC, Icecast, etc.)
            val fallbackTitle = customName?.takeIf { it.isNotBlank() }
                ?: url.substringAfterLast("/").substringBefore("?").ifBlank { "Stream Externo" }
            val track = AudioTrack(
                id = "ext_${shortHash(url)}",
                title = fallbackTitle,
                artist = URI(url).host ?: "Transmissão Externa",
                album = customName?.takeIf { it.isNotBlank() } ?: "Playlist Externa",
                durationMs = 0L,
                uri = url,
                mimeType = inferMimeFromUrl(url),
                isExternal = true,
                dateAddedSec = System.currentTimeMillis() / 1000L
            )
            return@withContext Result.success(
                ExternalPlaylistResult(
                    suggestedName = customName?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                    sourceUrl = url,
                    tracks = listOf(track)
                )
            )
        }

        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Erro ao baixar playlist (HTTP ${response.code}).")
                }
                val bodyText = response.body?.string().orEmpty()
                val tracks = if (lower.contains(".pls")) {
                    parsePlsContent(bodyText, url)
                } else {
                    parseM3uContent(bodyText, url)
                }

                // If it's an HLS master/media .m3u8 manifest with .ts/.aac segments rather than track list,
                // treat the URL itself as an HLS stream item for ExoPlayer!
                val finalTracks = if (tracks.isEmpty() || bodyText.contains("#EXT-X-TARGETDURATION") || bodyText.contains("#EXT-X-STREAM-INF")) {
                    listOf(
                        AudioTrack(
                            id = "hls_${shortHash(url)}",
                            title = customName?.takeIf { it.isNotBlank() } ?: "Stream HLS Ao Vivo",
                            artist = URI(url).host ?: "HLS Stream",
                            album = "Transmissão Externa",
                            durationMs = 0L,
                            uri = url,
                            mimeType = "application/x-mpegURL",
                            isExternal = true
                        )
                    )
                } else {
                    tracks
                }

                val name = customName?.takeIf { it.isNotBlank() }
                    ?: url.substringAfterLast("/").substringBeforeLast(".").ifBlank { "Playlist Externa" }

                ExternalPlaylistResult(
                    suggestedName = name,
                    sourceUrl = url,
                    tracks = finalTracks
                )
            }
        }
    }

    fun parseM3uContent(content: String, baseSource: String = ""): List<AudioTrack> {
        val tracks = mutableListOf<AudioTrack>()
        var pendingTitle: String? = null
        var pendingArtist: String? = null
        var pendingDurationMs = 0L

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val info = line.substringAfter(":")
                val durationSec = info.substringBefore(",").trim().toLongOrNull() ?: 0L
                pendingDurationMs = if (durationSec > 0) durationSec * 1000L else 0L
                val display = info.substringAfter(",", "").trim()
                if (display.contains(" - ")) {
                    pendingArtist = display.substringBefore(" - ").trim()
                    pendingTitle = display.substringAfter(" - ").trim()
                } else if (display.isNotBlank()) {
                    pendingTitle = display
                }
            } else if (!line.startsWith("#")) {
                if (line.startsWith("http://", ignoreCase = true) ||
                    line.startsWith("https://", ignoreCase = true) ||
                    line.startsWith("content://", ignoreCase = true)
                ) {
                    val isExt = line.startsWith("http", ignoreCase = true)
                    val title = pendingTitle ?: line.substringAfterLast("/").substringBefore("?").ifBlank { "Faixa Externa" }
                    val artist = pendingArtist ?: (runCatching { URI(line).host }.getOrNull() ?: "Playlist M3U")
                    tracks.add(
                        AudioTrack(
                            id = "m3u_${shortHash(baseSource + line)}",
                            title = title,
                            artist = artist,
                            album = "Playlist M3U",
                            durationMs = pendingDurationMs,
                            uri = line,
                            mimeType = inferMimeFromUrl(line),
                            isExternal = isExt,
                            dateAddedSec = System.currentTimeMillis() / 1000L
                        )
                    )
                }
                pendingTitle = null
                pendingArtist = null
                pendingDurationMs = 0L
            }
        }
        return tracks
    }

    fun parsePlsContent(content: String, baseSource: String = ""): List<AudioTrack> {
        val files = mutableMapOf<Int, String>()
        val titles = mutableMapOf<Int, String>()
        val lengths = mutableMapOf<Int, Long>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            when {
                key.startsWith("File", ignoreCase = true) -> {
                    key.drop(4).toIntOrNull()?.let { files[it] = value }
                }
                key.startsWith("Title", ignoreCase = true) -> {
                    key.drop(5).toIntOrNull()?.let { titles[it] = value }
                }
                key.startsWith("Length", ignoreCase = true) -> {
                    key.drop(6).toIntOrNull()?.let { idx ->
                        val sec = value.toLongOrNull() ?: 0L
                        lengths[idx] = if (sec > 0) sec * 1000L else 0L
                    }
                }
            }
        }

        return files.toSortedMap().mapNotNull { (idx, url) ->
            if (!isValidExternalUrl(url)) return@mapNotNull null
            val rawTitle = titles[idx] ?: "Stream #$idx"
            val artist = if (rawTitle.contains(" - ")) rawTitle.substringBefore(" - ") else (URI(url).host ?: "Playlist PLS")
            val title = if (rawTitle.contains(" - ")) rawTitle.substringAfter(" - ") else rawTitle
            AudioTrack(
                id = "pls_${shortHash(baseSource + url)}",
                title = title,
                artist = artist,
                album = "Playlist PLS",
                durationMs = lengths[idx] ?: 0L,
                uri = url,
                mimeType = inferMimeFromUrl(url),
                isExternal = true,
                dateAddedSec = System.currentTimeMillis() / 1000L
            )
        }
    }

    private fun inferMimeFromUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("flac") -> "audio/flac"
            lower.contains(".opus") -> "audio/opus"
            lower.contains(".ogg") -> "audio/ogg"
            lower.contains(".aac") || lower.contains(".m4a") -> "audio/mp4"
            lower.contains(".m3u8") -> "application/x-mpegURL"
            lower.contains(".mpd") -> "application/dash+xml"
            else -> "audio/mpeg"
        }
    }

    private fun shortHash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        /**
         * Real, publicly accessible, free Hi-Fi internet radio playlists (SomaFM & Radio Paradise)
         * so users can test external playlists, real-time FFT spectrum, FLAC/AAC decoding, and 10-band EQ immediately.
         */
        val CURATED_HIFI_EXTERNAL_PLAYLISTS = listOf(
            CuratedExternalPlaylist(
                name = "Neon Synthwave & Electronic Hi-Fi",
                description = "Transmissões externas SomaFM em alta definição — Synthwave, Vaporwave e Cyber Beats",
                genreTag = "Synthwave • Eletrônica",
                qualityTag = "AAC / MP3 256k",
                tracks = listOf(
                    AudioTrack(
                        id = "ext_somafm_defcon",
                        title = "DEF CON Radio — Cyberpunk Beats",
                        artist = "SomaFM Live",
                        album = "Neon Synthwave Hi-Fi",
                        durationMs = 0L,
                        uri = "https://ice1.somafm.com/defcon-256-mp3",
                        mimeType = "audio/mpeg",
                        bitrateKbps = 256,
                        sampleRateHz = 44100,
                        isExternal = true
                    ),
                    AudioTrack(
                        id = "ext_somafm_vaporwaves",
                        title = "Vaporwaves — Midnight Neon",
                        artist = "SomaFM Live",
                        album = "Neon Synthwave Hi-Fi",
                        durationMs = 0L,
                        uri = "https://ice1.somafm.com/vaporwaves-128-mp3",
                        mimeType = "audio/mpeg",
                        bitrateKbps = 128,
                        sampleRateHz = 44100,
                        isExternal = true
                    ),
                    AudioTrack(
                        id = "ext_somafm_groovesalad",
                        title = "Groove Salad — Ambient Downtempo",
                        artist = "SomaFM Live",
                        album = "Neon Synthwave Hi-Fi",
                        durationMs = 0L,
                        uri = "https://ice1.somafm.com/groovesalad-256-mp3",
                        mimeType = "audio/mpeg",
                        bitrateKbps = 256,
                        sampleRateHz = 44100,
                        isExternal = true
                    ),
                    AudioTrack(
                        id = "ext_somafm_spacestation",
                        title = "Space Station Soma — Deep Space",
                        artist = "SomaFM Live",
                        album = "Neon Synthwave Hi-Fi",
                        durationMs = 0L,
                        uri = "https://ice1.somafm.com/spacestation-128-mp3",
                        mimeType = "audio/mpeg",
                        bitrateKbps = 128,
                        sampleRateHz = 44100,
                        isExternal = true
                    )
                )
            ),
            CuratedExternalPlaylist(
                name = "Audiófilo Lossless & Lounge",
                description = "Streams externos de alta fidelidade FLAC e AAC para testar o equalizador de 10 bandas",
                genreTag = "FLAC Lossless • Eclectic",
                qualityTag = "FLAC / AAC 320k",
                tracks = listOf(
                    AudioTrack(
                        id = "ext_rp_main_flac",
                        title = "Radio Paradise — Main Mix (FLAC)",
                        artist = "Radio Paradise",
                        album = "Audiófilo Lossless",
                        durationMs = 0L,
                        uri = "https://stream.radioparadise.com/flac",
                        mimeType = "audio/flac",
                        bitrateKbps = 900,
                        sampleRateHz = 44100,
                        isExternal = true
                    ),
                    AudioTrack(
                        id = "ext_rp_mellow_aac",
                        title = "Radio Paradise — Mellow Mix (320k)",
                        artist = "Radio Paradise",
                        album = "Audiófilo Lossless",
                        durationMs = 0L,
                        uri = "https://stream.radioparadise.com/mellow-320",
                        mimeType = "audio/mp4",
                        bitrateKbps = 320,
                        sampleRateHz = 44100,
                        isExternal = true
                    ),
                    AudioTrack(
                        id = "ext_somafm_lush",
                        title = "Lush — Dream Pop & Eletrônica Suave",
                        artist = "SomaFM Live",
                        album = "Audiófilo Lossless",
                        durationMs = 0L,
                        uri = "https://ice1.somafm.com/lush-128-mp3",
                        mimeType = "audio/mpeg",
                        bitrateKbps = 128,
                        sampleRateHz = 44100,
                        isExternal = true
                    )
                )
            )
        )
    }
}
