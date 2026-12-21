package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.NeonThemePalette
import com.example.model.ThemeAppearanceMode
import com.example.model.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.neonFallsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "neonfalls_settings"
)

data class AppSettings(
    val themePalette: NeonThemePalette = NeonThemePalette.PURPLE_NEON,
    val appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.AUTOMATIC,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.NEON_BARS,
    val eqEnabled: Boolean = true,
    val eqBandsDb: List<Float> = List(10) { 0f },
    val eqPreampDb: Float = 0f,
    val bassBoost: Float = 0f,
    val stereoWidth: Float = 0f,
    val activePresetName: String = "Flat (Referência)",
    val gaplessPlayback: Boolean = true,
    val highResArtworkAutoFetch: Boolean = true,
    val autoFetchSyncedLyrics: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_BANDS_CSV = stringPreferencesKey("eq_bands_csv")
        val EQ_PREAMP = floatPreferencesKey("eq_preamp")
        val BASS_BOOST = floatPreferencesKey("bass_boost")
        val STEREO_WIDTH = floatPreferencesKey("stereo_width")
        val ACTIVE_PRESET = stringPreferencesKey("active_preset")
        val GAPLESS = booleanPreferencesKey("gapless")
        val HIGH_RES_ARTWORK = booleanPreferencesKey("high_res_artwork")
        val AUTO_LYRICS = booleanPreferencesKey("auto_lyrics")
    }

    val settingsFlow: Flow<AppSettings> = context.neonFallsDataStore.data.map { prefs ->
        val palette = prefs[Keys.THEME_PALETTE]?.let {
            runCatching { NeonThemePalette.valueOf(it) }.getOrNull()
        } ?: NeonThemePalette.PURPLE_NEON

        val appearance = prefs[Keys.APPEARANCE_MODE]?.let {
            runCatching { ThemeAppearanceMode.valueOf(it) }.getOrNull()
        } ?: ThemeAppearanceMode.AUTOMATIC

        val viz = prefs[Keys.VISUALIZER_STYLE]?.let {
            runCatching { VisualizerStyle.valueOf(it) }.getOrNull()
        } ?: VisualizerStyle.NEON_BARS

        val bands = prefs[Keys.EQ_BANDS_CSV]
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 }
            ?: List(10) { 0f }

        AppSettings(
            themePalette = palette,
            appearanceMode = appearance,
            visualizerStyle = viz,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
            eqBandsDb = bands,
            eqPreampDb = prefs[Keys.EQ_PREAMP] ?: 0f,
            bassBoost = prefs[Keys.BASS_BOOST] ?: 0f,
            stereoWidth = prefs[Keys.STEREO_WIDTH] ?: 0f,
            activePresetName = prefs[Keys.ACTIVE_PRESET] ?: "Flat (Referência)",
            gaplessPlayback = prefs[Keys.GAPLESS] ?: true,
            highResArtworkAutoFetch = prefs[Keys.HIGH_RES_ARTWORK] ?: true,
            autoFetchSyncedLyrics = prefs[Keys.AUTO_LYRICS] ?: true
        )
    }

    suspend fun setThemePalette(palette: NeonThemePalette) {
        context.neonFallsDataStore.edit { it[Keys.THEME_PALETTE] = palette.name }
    }

    suspend fun setAppearanceMode(mode: ThemeAppearanceMode) {
        context.neonFallsDataStore.edit { it[Keys.APPEARANCE_MODE] = mode.name }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.neonFallsDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun updateEqState(
        enabled: Boolean,
        bandsDb: List<Float>,
        preampDb: Float,
        bassBoost: Float,
        stereoWidth: Float,
        presetName: String
    ) {
        context.neonFallsDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_BANDS_CSV] = bandsDb.joinToString(",")
            it[Keys.EQ_PREAMP] = preampDb
            it[Keys.BASS_BOOST] = bassBoost
            it[Keys.STEREO_WIDTH] = stereoWidth
            it[Keys.ACTIVE_PRESET] = presetName
        }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.neonFallsDataStore.edit { it[Keys.GAPLESS] = enabled }
    }

    suspend fun setHighResArtworkAutoFetch(enabled: Boolean) {
        context.neonFallsDataStore.edit { it[Keys.HIGH_RES_ARTWORK] = enabled }
    }

    suspend fun setAutoFetchLyrics(enabled: Boolean) {
        context.neonFallsDataStore.edit { it[Keys.AUTO_LYRICS] = enabled }
    }
}
