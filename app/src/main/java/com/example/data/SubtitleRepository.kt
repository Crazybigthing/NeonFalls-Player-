package com.example.data

import android.content.Context
import android.net.Uri
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ParsedVideoQuery(
    val cleanTitle: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null
) {
    val isSeries: Boolean get() = season != null && episode != null
    val formattedEpisodeTag: String?
        get() = if (season != null && episode != null) {
            "T${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
        } else null
}

data class OnlineSubtitleOption(
    val id: String,
    val title: String,
    val languageCode: String,
    val languageLabel: String,
    val downloadUrl: String,
    val sourceLabel: String
)

data class SubtitleSearchResult(
    val parsedQuery: ParsedVideoQuery,
    val matchedMediaTitle: String? = null,
    val options: List<OnlineSubtitleOption> = emptyList(),
    val errorMessage: String? = null
)

data class DownloadedSubtitle(
    val localUri: Uri,
    val mimeType: String,
    val label: String,
    val languageCode: String
)

class SubtitleRepository(private val context: Context) {

    private val publicOnlyDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            val safe = addresses.filterNot { addr ->
                addr.isLoopbackAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isAnyLocalAddress ||
                    addr.isMulticastAddress
            }
            if (safe.isEmpty()) {
                throw SecurityException("Endereço de rede privado ou não permitido.")
            }
            return safe
        }
    }

    private val client = OkHttpClient.Builder()
        .dns(publicOnlyDns)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val seriesRegexList = listOf(
        Regex("""(?i)\bS(\d{1,2})\s*[._ -]?\s*E(\d{1,3})\b"""),
        Regex("""(?i)\bT(\d{1,2})\s*[._ -]?\s*E(\d{1,3})\b"""),
        Regex("""(?i)\b(\d{1,2})x(\d{1,3})\b"""),
        Regex("""(?i)\b(?:season|temporada)\s*(\d{1,2})\s*(?:episode|episodio|ep)\s*(\d{1,3})\b""")
    )

    private val yearRegex = Regex("""\b(19[2-9]\d|20[0-3]\d)\b""")

    private val noiseTokensRegex = Regex(
        """(?i)\b(2160p|1080p|720p|480p|360p|4k|uhd|hdr|hdr10|dv|bluray|blu-ray|brrip|bdrip|web-dl|webdl|webrip|hdrip|dvdrip|cam|ts|x264|x265|h264|h265|hevc|av1|xvid|divx|aac|ac3|eac3|dts|atmos|truehd|5\.1|7\.1|10bit|8bit|dual|dublado|legendado|nacional|proper|repack|extended|unrated|directors|cut|remux|yify|yts|rarbg|amzn|nf|dsnp|hmax)\b"""
    )

    fun parseVideoFilename(rawName: String): ParsedVideoQuery {
        var working = rawName
            .substringAfterLast('/')
            .replace(Regex("""(?i)\.(mp4|mkv|m4v|avi|webm|mov)$"""), "")
            .replace(Regex("""[\[\]{}()]"""), " ")
            .replace(Regex("""[._]+"""), " ")
            .replace(" - ", " ")
            .trim()

        var season: Int? = null
        var episode: Int? = null
        for (regex in seriesRegexList) {
            val match = regex.find(working)
            if (match != null) {
                season = match.groupValues[1].toIntOrNull()
                episode = match.groupValues[2].toIntOrNull()
                working = working.substring(0, match.range.first).trim()
                break
            }
        }

        val yearMatch = yearRegex.findAll(working).lastOrNull()
        val year = yearMatch?.groupValues?.get(1)?.toIntOrNull()
        if (yearMatch != null && yearMatch.range.first > 1) {
            working = working.substring(0, yearMatch.range.first).trim()
        }

        val noiseMatch = noiseTokensRegex.find(working)
        if (noiseMatch != null && noiseMatch.range.first > 1) {
            working = working.substring(0, noiseMatch.range.first).trim()
        }

        val cleaned = working
            .replace(noiseTokensRegex, " ")
            .replace(Regex("""[-–—]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { rawName.substringBeforeLast('.').replace('_', ' ').trim() }

        return ParsedVideoQuery(
            cleanTitle = cleaned,
            year = year,
            season = season,
            episode = episode
        )
    }

    suspend fun searchOnlineSubtitles(
        rawQuery: String,
        preferredLangFilter: String = "all"
    ): SubtitleSearchResult = withContext(Dispatchers.IO) {
        val parsed = parseVideoFilename(rawQuery)
        if (parsed.cleanTitle.isBlank()) {
            return@withContext SubtitleSearchResult(
                parsedQuery = parsed,
                errorMessage = "Digite o nome do filme ou série para buscar legendas."
            )
        }

        val mediaMatch = resolveImdbMatch(parsed)
            ?: return@withContext SubtitleSearchResult(
                parsedQuery = parsed,
                errorMessage = "Nenhum filme ou série encontrado para \"${parsed.cleanTitle}\". Tente simplificar o nome."
            )

        val rawOptions = fetchStremioOpenSubtitles(
            imdbId = mediaMatch.imdbId,
            isSeries = parsed.isSeries || mediaMatch.isSeries,
            season = parsed.season ?: 1,
            episode = parsed.episode ?: 1,
            mediaTitle = mediaMatch.title
        )

        val filtered = when (preferredLangFilter) {
            "pt" -> rawOptions.filter { isPortuguese(it.languageCode) }
            "en" -> rawOptions.filter { isEnglish(it.languageCode) }
            "es" -> rawOptions.filter { isSpanish(it.languageCode) }
            else -> rawOptions
        }.ifEmpty { rawOptions }

        val sorted = filtered.sortedWith(
            compareBy<OnlineSubtitleOption> { languagePriority(it.languageCode) }
                .thenBy { it.title }
        )

        SubtitleSearchResult(
            parsedQuery = parsed,
            matchedMediaTitle = mediaMatch.title,
            options = sorted,
            errorMessage = if (sorted.isEmpty()) {
                "Nenhuma legenda online disponível para \"${mediaMatch.title}\"."
            } else null
        )
    }

    suspend fun downloadSubtitleToCache(option: OnlineSubtitleOption): Result<DownloadedSubtitle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val parsedUrl = option.downloadUrl.toHttpUrlOrNull()
                    ?: throw IllegalArgumentException("Endereço de legenda inválido.")

                if (parsedUrl.scheme != "https" && parsedUrl.scheme != "http") {
                    throw SecurityException("Protocolo não permitido para legenda.")
                }

                // Block loopback / private / link-local addresses before connecting
                val resolvedAddresses = InetAddress.getAllByName(parsedUrl.host)
                for (addr in resolvedAddresses) {
                    if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress) {
                        throw SecurityException("Endereço de rede não permitido.")
                    }
                }

                val request = Request.Builder()
                    .url(parsedUrl)
                    .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                    .build()

                val bytes = client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Falha ao baixar legenda (HTTP ${resp.code}).")
                    }
                    val body = resp.body ?: throw IllegalStateException("Resposta de legenda vazia.")
                    val maxBytes = 2 * 1024 * 1024 // 2 MB cap
                    val rawBytes = body.byteStream().use { input ->
                        val buffer = ByteArray(8192)
                        val out = java.io.ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                throw IllegalStateException("Arquivo de legenda excede o limite de 2 MB.")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toByteArray()
                    }
                    if (rawBytes.isEmpty()) {
                        throw IllegalStateException("Arquivo de legenda vazio.")
                    }
                    rawBytes
                }

                val textPreview = String(bytes, 0, minOf(bytes.size, 128), Charsets.UTF_8)
                val isVtt = textPreview.contains("WEBVTT", ignoreCase = true) ||
                    parsedUrl.encodedPath.endsWith(".vtt", ignoreCase = true)
                val ext = if (isVtt) "vtt" else "srt"
                val mimeType = if (isVtt) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP

                val baseDir = File(context.cacheDir, "subtitles").apply { mkdirs() }.canonicalFile
                val safeHash = sha256Hex("${option.id}:${option.downloadUrl}").take(24)
                val outFile = File(baseDir, "sub_$safeHash.$ext").canonicalFile
                if (!outFile.path.startsWith(baseDir.path + File.separator)) {
                    throw SecurityException("Caminho de arquivo de legenda inválido.")
                }

                outFile.writeBytes(bytes)

                DownloadedSubtitle(
                    localUri = Uri.fromFile(outFile),
                    mimeType = mimeType,
                    label = "${option.languageLabel} • ${option.title}",
                    languageCode = option.languageCode
                )
            }
        }

    private data class ImdbMediaMatch(
        val imdbId: String,
        val title: String,
        val isSeries: Boolean
    )

    private fun resolveImdbMatch(parsed: ParsedVideoQuery): ImdbMediaMatch? {
        if (parsed.isSeries) {
            queryTvMazeImdb(parsed.cleanTitle)?.let { return it }
        }
        queryImdbSuggestion(parsed)?.let { return it }
        if (!parsed.isSeries) {
            queryTvMazeImdb(parsed.cleanTitle)?.let { return it }
        }
        return null
    }

    private fun queryImdbSuggestion(parsed: ParsedVideoQuery): ImdbMediaMatch? {
        return runCatching {
            val encoded = URLEncoder.encode(parsed.cleanTitle.lowercase(), "UTF-8").replace("+", "%20")
            val url = "https://v3.sg.media-imdb.com/suggestion/x/$encoded.json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val items = root.optJSONArray("d") ?: return@use null
                val candidates = mutableListOf<Triple<ImdbMediaMatch, Int?, Int>>()
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    if (!id.startsWith("tt")) continue
                    val label = obj.optString("l", parsed.cleanTitle)
                    val qid = obj.optString("qid", "").lowercase()
                    val year = obj.optInt("y", 0).takeIf { it > 0 }
                    val isSeries = qid.contains("series") || qid.contains("tv")
                    var score = 0
                    if (parsed.isSeries == isSeries) score += 4
                    if (parsed.year != null && year == parsed.year) score += 5
                    if (label.equals(parsed.cleanTitle, ignoreCase = true)) score += 3
                    candidates.add(Triple(ImdbMediaMatch(id, label, isSeries), year, score))
                }
                candidates.maxByOrNull { it.third }?.first
            }
        }.getOrNull()
    }

    private fun queryTvMazeImdb(title: String): ImdbMediaMatch? {
        return runCatching {
            val url = "https://api.tvmaze.com/search/shows".toHttpUrl().newBuilder()
                .addQueryParameter("q", title)
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val show = arr.optJSONObject(i)?.optJSONObject("show") ?: continue
                    val externals = show.optJSONObject("externals") ?: continue
                    val imdb = externals.optString("imdb", "")
                    if (imdb.startsWith("tt")) {
                        val name = show.optString("name", title)
                        return@use ImdbMediaMatch(imdb, name, isSeries = true)
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun fetchStremioOpenSubtitles(
        imdbId: String,
        isSeries: Boolean,
        season: Int,
        episode: Int,
        mediaTitle: String
    ): List<OnlineSubtitleOption> {
        val safeImdb = imdbId.filter { it.isLetterOrDigit() }
        if (!safeImdb.startsWith("tt")) return emptyList()

        val url = if (isSeries) {
            "https://opensubtitles-v3.strem.io/subtitles/series/$safeImdb:$season:$episode.json"
        } else {
            "https://opensubtitles-v3.strem.io/subtitles/movie/$safeImdb.json"
        }

        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NeonFallsPlayer/1.0 (Android)")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("subtitles") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val subUrl = item.optString("url", "").trim()
                        if (!subUrl.startsWith("https://") && !subUrl.startsWith("http://")) continue
                        val lang = item.optString("lang", "und").lowercase()
                        val id = item.optString("id", "sub_$i")
                        val releaseName = item.optString("subName", "")
                            .ifBlank { item.optString("file_name", "") }
                            .ifBlank { "$mediaTitle (#${i + 1})" }
                        add(
                            OnlineSubtitleOption(
                                id = id,
                                title = releaseName,
                                languageCode = lang,
                                languageLabel = mapLanguageLabel(lang),
                                downloadUrl = subUrl,
                                sourceLabel = "OpenSubtitles"
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun isPortuguese(lang: String): Boolean {
        val l = lang.lowercase()
        return l == "pob" || l == "por" || l == "pt" || l == "pt-br" || l == "pt-pt" || l.startsWith("pb")
    }

    private fun isEnglish(lang: String): Boolean {
        val l = lang.lowercase()
        return l == "eng" || l == "en" || l.startsWith("en-")
    }

    private fun isSpanish(lang: String): Boolean {
        val l = lang.lowercase()
        return l == "spa" || l == "es" || l.startsWith("es-")
    }

    private fun languagePriority(lang: String): Int = when {
        lang.lowercase() in setOf("pob", "pt-br", "pb") -> 0
        lang.lowercase() in setOf("por", "pt", "pt-pt") -> 1
        isEnglish(lang) -> 2
        isSpanish(lang) -> 3
        else -> 4
    }

    private fun mapLanguageLabel(lang: String): String = when (lang.lowercase()) {
        "pob", "pt-br", "pb" -> "Português (BR)"
        "por", "pt", "pt-pt" -> "Português"
        "eng", "en" -> "Inglês"
        "spa", "es" -> "Espanhol"
        "fre", "fra", "fr" -> "Francês"
        "ita", "it" -> "Italiano"
        "ger", "deu", "de" -> "Alemão"
        "jpn", "ja" -> "Japonês"
        "kor", "ko" -> "Coreano"
        else -> lang.uppercase().ifBlank { "Desconhecido" }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
