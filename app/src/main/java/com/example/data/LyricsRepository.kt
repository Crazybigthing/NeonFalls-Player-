package com.example.data

import com.example.model.AudioTrack
import com.example.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LyricsLookupResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val sourceLabel: String = "",
    val rawLrc: String? = null
)

class LyricsRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val lrcRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")

    fun parseLrc(rawLrc: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        rawLrc.lineSequence().forEach { line ->
            val trimmed = line.trim()
            val match = lrcRegex.find(trimmed)
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(
                        LyricLine(
                            timestampMs = min * 60_000L + sec * 1000L + millis,
                            text = text
                        )
                    )
                }
            }
        }
        return lines.sortedBy { it.timestampMs }
    }

    suspend fun fetchLyricsForTrack(track: AudioTrack): LyricsLookupResult = withContext(Dispatchers.IO) {
        // 1. Check embedded or user-attached LRC first
        if (!track.lrcContent.isNullOrBlank()) {
            val parsed = parseLrc(track.lrcContent)
            return@withContext LyricsLookupResult(
                syncedLines = parsed,
                plainLyrics = if (parsed.isEmpty()) track.lrcContent else null,
                sourceLabel = "Arquivo .LRC Local",
                rawLrc = track.lrcContent
            )
        }

        // 2. Query LRCLIB public API (free, open, no API key required)
        val exactResult = queryLrclibExact(track)
        if (exactResult != null) return@withContext exactResult

        val searchResult = queryLrclibSearch(track.title, track.artist)
        if (searchResult != null) return@withContext searchResult

        LyricsLookupResult()
    }

    suspend fun searchLyricsManual(query: String): LyricsLookupResult = withContext(Dispatchers.IO) {
        queryLrclibSearch(query, "") ?: LyricsLookupResult()
    }

    private fun queryLrclibExact(track: AudioTrack): LyricsLookupResult? {
        return runCatching {
            val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", track.title)
                .addQueryParameter("artist_name", track.artist)
            if (track.album.isNotBlank() && !track.album.contains("desconhecido", ignoreCase = true)) {
                urlBuilder.addQueryParameter("album_name", track.album)
            }
            if (track.durationMs > 1000L) {
                urlBuilder.addQueryParameter("duration", (track.durationMs / 1000L).toString())
            }
            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                extractFromLrclibJson(json)
            }
        }.getOrNull()
    }

    private fun queryLrclibSearch(title: String, artist: String): LyricsLookupResult? {
        return runCatching {
            val q = listOf(title, artist)
                .filter { it.isNotBlank() && !it.contains("desconhecido", ignoreCase = true) }
                .joinToString(" ")
            if (q.isBlank()) return@runCatching null

            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
                if (arr.length() == 0) return@use null
                // Prefer the first item with syncedLyrics
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val synced = obj.optString("syncedLyrics", "")
                    if (synced.isNotBlank()) {
                        return@use extractFromLrclibJson(obj)
                    }
                }
                extractFromLrclibJson(arr.getJSONObject(0))
            }
        }.getOrNull()
    }

    private fun extractFromLrclibJson(json: JSONObject): LyricsLookupResult? {
        val synced = json.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        val plain = json.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (synced == null && plain == null) return null
        val parsed = synced?.let { parseLrc(it) }.orEmpty()
        return LyricsLookupResult(
            syncedLines = parsed,
            plainLyrics = plain,
            sourceLabel = if (parsed.isNotEmpty()) "LRCLIB Sincronizado" else "LRCLIB Texto",
            rawLrc = synced
        )
    }

    /**
     * Fetches high-resolution (1000x1000) album artwork URL via public iTunes Search API
     * when a local track or external stream lacks embedded artwork.
     */
    suspend fun fetchHighResArtworkUrl(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val term = listOf(artist, title)
            .filter { it.isNotBlank() && !it.contains("desconhecido", ignoreCase = true) }
            .joinToString(" ")
        if (term.isBlank()) return@withContext null

        runCatching {
            val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", term)
                .addQueryParameter("media", "music")
                .addQueryParameter("entity", "song")
                .addQueryParameter("limit", "1")
                .build()

            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val results = root.optJSONArray("results") ?: return@use null
                if (results.length() == 0) return@use null
                val art100 = results.getJSONObject(0).optString("artworkUrl100", "")
                if (art100.isBlank()) null else art100.replace("100x100bb", "1000x1000bb")
            }
        }.getOrNull()
    }
}
