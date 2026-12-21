package com.example.model

enum class NeonThemePalette(val labelPt: String, val subtitlePt: String) {
    PURPLE_NEON(
        labelPt = "Preto & Roxo Neon",
        subtitlePt = "Obsidiana profunda com brilho violeta elétrico"
    ),
    GREEN_NEON(
        labelPt = "Preto & Verde Neon",
        subtitlePt = "Obsidiana profunda com pulso esmeralda cyber"
    )
}

enum class ThemeAppearanceMode(val labelPt: String, val subtitlePt: String) {
    AUTOMATIC(
        labelPt = "Modo Escuro Automático",
        subtitlePt = "Acompanha o tema claro/escuro do sistema"
    ),
    DARK_ALWAYS(
        labelPt = "OLED Preto Neon",
        subtitlePt = "Fundo preto absoluto sempre ativo"
    ),
    LIGHT_NEON(
        labelPt = "Estúdio Claro Neon",
        subtitlePt = "Superfície clara com destaques neon"
    )
}

enum class VisualizerStyle(val labelPt: String) {
    NEON_BARS("Barras Neon"),
    MIRROR_WAVE("Ondas Espelhadas"),
    RADIAL_PULSE("Halo Radial")
}

enum class RepeatModeOption(val labelPt: String) {
    OFF("Desativado"),
    ALL("Repetir Tudo"),
    ONE("Repetir Faixa")
}

data class AudioTrack(
    val id: String,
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
    val bitDepth: Int = 16,
    val isExternal: Boolean = false,
    val lrcContent: String? = null,
    val dateAddedSec: Long = 0L
) {
    val formatLabel: String
        get() {
            val lowerMime = mimeType.lowercase()
            val lowerUri = uri.lowercase()
            return when {
                lowerMime.contains("flac") || lowerUri.endsWith(".flac") -> "FLAC"
                lowerMime.contains("opus") || lowerUri.endsWith(".opus") -> "OPUS"
                lowerMime.contains("ogg") || lowerMime.contains("vorbis") || lowerUri.endsWith(".ogg") -> "OGG"
                lowerMime.contains("wav") || lowerMime.contains("pcm") || lowerUri.endsWith(".wav") -> "WAV"
                lowerMime.contains("alac") -> "ALAC"
                lowerMime.contains("mp4") || lowerMime.contains("aac") || lowerUri.endsWith(".m4a") || lowerUri.endsWith(".aac") -> "AAC"
                lowerMime.contains("mpeg") || lowerUri.endsWith(".mp3") -> "MP3"
                lowerUri.contains(".m3u8") -> "HLS"
                lowerUri.contains(".mpd") -> "DASH"
                isExternal -> "STREAM"
                else -> "AUDIO"
            }
        }
}

data class AudioQualityTelemetry(
    val codecLabel: String = "HI-RES DSP",
    val sampleRateHz: Int = 48000,
    val bitrateKbps: Int = 0,
    val channelCount: Int = 2,
    val isLossless: Boolean = false
) {
    fun formattedBadge(): String {
        val khz = if (sampleRateHz > 0) {
            val value = sampleRateHz / 1000.0
            if (value % 1.0 == 0.0) "${value.toInt()} kHz" else String.format("%.1f kHz", value)
        } else {
            "48 kHz"
        }
        val bitPart = if (bitrateKbps > 0) " • $bitrateKbps kbps" else ""
        val chPart = if (channelCount > 2) " • ${channelCount}ch" else ""
        return "$codecLabel • $khz$bitPart$chPart"
    }
}

data class AudioPlaylist(
    val id: Long,
    val name: String,
    val description: String = "",
    val isExternal: Boolean = false,
    val sourceUrl: String? = null,
    val coverUri: String? = null,
    val trackCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

data class VideoItem(
    val id: String,
    val title: String,
    val uri: String,
    val thumbnailUri: String? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "video/mp4",
    val addedAt: Long = System.currentTimeMillis()
) {
    val formatLabel: String
        get() {
            val lowerMime = mimeType.lowercase()
            val lowerUri = uri.lowercase()
            val lowerTitle = title.lowercase()
            return if (lowerMime.contains("matroska") || lowerUri.endsWith(".mkv") || lowerTitle.endsWith(".mkv")) {
                "MKV"
            } else {
                "MP4"
            }
        }

    val resolutionLabel: String?
        get() {
            val shortSide = minOf(width, height)
            val longSide = maxOf(width, height)
            return when {
                longSide >= 3800 || shortSide >= 2100 -> "4K"
                shortSide >= 1080 -> "1080p"
                shortSide >= 720 -> "720p"
                shortSide >= 480 -> "480p"
                shortSide > 0 -> "${shortSide}p"
                else -> null
            }
        }
}

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class SpectrumFrame(
    val bars: FloatArray = FloatArray(36),
    val peaks: FloatArray = FloatArray(36),
    val waveform: FloatArray = FloatArray(64),
    val beatIntensity: Float = 0f,
    val isActive: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpectrumFrame) return false
        return beatIntensity == other.beatIntensity &&
            isActive == other.isActive &&
            bars.contentEquals(other.bars) &&
            peaks.contentEquals(other.peaks) &&
            waveform.contentEquals(other.waveform)
    }

    override fun hashCode(): Int {
        var result = bars.contentHashCode()
        result = 31 * result + peaks.contentHashCode()
        result = 31 * result + waveform.contentHashCode()
        result = 31 * result + beatIntensity.hashCode()
        result = 31 * result + isActive.hashCode()
        return result
    }
}

data class EqPresetModel(
    val id: Long = 0L,
    val name: String,
    val gainsDb: List<Float>, // Exactly 10 bands
    val preampDb: Float = 0f,
    val bassBoost: Float = 0f,
    val stereoWidth: Float = 0f,
    val isBuiltIn: Boolean = false
)

object EqConstants {
    val BAND_FREQUENCIES_HZ = listOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )
    val BAND_LABELS = listOf(
        "31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
    )
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f

    val BUILT_IN_PRESETS = listOf(
        EqPresetModel(
            id = -1,
            name = "Flat (Referência)",
            gainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -2,
            name = "Graves Profundos",
            gainsDb = listOf(7.5f, 6.5f, 5.0f, 2.5f, 0.5f, 0f, 1.0f, 2.0f, 2.5f, 3.0f),
            preampDb = -1.5f,
            bassBoost = 0.45f,
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -3,
            name = "Eletrônica / Club",
            gainsDb = listOf(6.0f, 5.0f, 2.5f, 0f, -1.5f, 1.5f, 3.0f, 4.5f, 5.5f, 6.0f),
            preampDb = -1.0f,
            bassBoost = 0.35f,
            stereoWidth = 0.35f,
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -4,
            name = "Rock / Metal",
            gainsDb = listOf(4.5f, 3.5f, 2.0f, -1.0f, -2.0f, 1.0f, 3.5f, 5.0f, 4.5f, 3.5f),
            preampDb = -1.0f,
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -5,
            name = "Pop / Vocal",
            gainsDb = listOf(-1.0f, 1.0f, 2.5f, 3.5f, 4.5f, 4.0f, 2.5f, 1.5f, 1.0f, 0.5f),
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -6,
            name = "Audiófilo Hi-Fi",
            gainsDb = listOf(2.0f, 1.5f, 0.5f, 0f, 0.5f, 1.0f, 1.5f, 2.5f, 3.5f, 4.0f),
            stereoWidth = 0.25f,
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -7,
            name = "Acústico / Jazz",
            gainsDb = listOf(1.5f, 2.0f, 2.5f, 1.5f, 0.5f, 1.0f, 2.0f, 2.5f, 2.0f, 1.0f),
            stereoWidth = 0.2f,
            isBuiltIn = true
        ),
        EqPresetModel(
            id = -8,
            name = "Lo-Fi Quente",
            gainsDb = listOf(3.0f, 4.0f, 3.0f, 1.5f, 0.5f, -1.0f, -2.5f, -4.0f, -5.5f, -6.5f),
            bassBoost = 0.2f,
            isBuiltIn = true
        )
    )
}
