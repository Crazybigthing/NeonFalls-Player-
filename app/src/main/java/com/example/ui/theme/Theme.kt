package com.example.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.model.NeonThemePalette
import com.example.model.ThemeAppearanceMode

@Immutable
data class NeonAccentTokens(
    val glowPrimary: Color,
    val glowSecondary: Color,
    val glowTertiary: Color,
    val cardBorder: Color,
    val glassSurface: Color,
    val isDark: Boolean,
    val palette: NeonThemePalette,
    @DrawableRes val defaultAlbumArtRes: Int
)

val LocalNeonAccents = staticCompositionLocalOf {
    NeonAccentTokens(
        glowPrimary = NeonPurplePrimary,
        glowSecondary = NeonMagentaSecondary,
        glowTertiary = NeonVioletTertiary,
        cardBorder = Color(0x4DB83BFF),
        glassSurface = Color(0xCC12101F),
        isDark = true,
        palette = NeonThemePalette.PURPLE_NEON,
        defaultAlbumArtRes = R.drawable.img_album_default_art_1797877083320
    )
}

private val PurpleNeonDarkScheme = darkColorScheme(
    primary = NeonPurplePrimary,
    onPrimary = Color(0xFF150026),
    primaryContainer = NeonPurpleContainerDark,
    onPrimaryContainer = NeonPurpleOnContainerDark,
    secondary = NeonMagentaSecondary,
    onSecondary = Color(0xFF1C0024),
    secondaryContainer = Color(0xFF3A124C),
    onSecondaryContainer = Color(0xFFFAD4FF),
    tertiary = NeonVioletTertiary,
    onTertiary = Color.White,
    background = ObsidianBlack,
    onBackground = InkPureWhite,
    surface = ObsidianSurface,
    onSurface = InkPureWhite,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = InkMutedDark,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF221E36),
    error = NeonError,
    onError = Color.White
)

private val PurpleNeonLightScheme = lightColorScheme(
    primary = PurpleLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDD9FF),
    onPrimaryContainer = Color(0xFF2B0052),
    secondary = PurpleLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6D9FF),
    onSecondaryContainer = Color(0xFF39004D),
    tertiary = Color(0xFF5B35D5),
    onTertiary = Color.White,
    background = PurpleLightBackground,
    onBackground = PurpleLightOnSurface,
    surface = PurpleLightSurface,
    onSurface = PurpleLightOnSurface,
    surfaceVariant = PurpleLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF53486B),
    outline = Color(0xFFCBBEE6),
    outlineVariant = Color(0xFFE2D8F5),
    error = Color(0xFFD32F2F),
    onError = Color.White
)

private val GreenNeonDarkScheme = darkColorScheme(
    primary = NeonGreenPrimary,
    onPrimary = Color(0xFF002412),
    primaryContainer = NeonGreenContainerDark,
    onPrimaryContainer = NeonGreenOnContainerDark,
    secondary = NeonLimeSecondary,
    onSecondary = Color(0xFF042400),
    secondaryContainer = Color(0xFF123A10),
    onSecondaryContainer = Color(0xFFD5FFCC),
    tertiary = NeonMintTertiary,
    onTertiary = Color(0xFF002119),
    background = ObsidianGreenBlack,
    onBackground = InkPureWhite,
    surface = ObsidianGreenSurface,
    onSurface = InkPureWhite,
    surfaceVariant = ObsidianGreenElevated,
    onSurfaceVariant = InkMutedGreenDark,
    outline = ObsidianGreenOutline,
    outlineVariant = Color(0xFF172E23),
    error = NeonError,
    onError = Color.White
)

private val GreenNeonLightScheme = lightColorScheme(
    primary = GreenLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8F7DF),
    onPrimaryContainer = Color(0xFF002B16),
    secondary = GreenLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4FBE6),
    onSecondaryContainer = Color(0xFF00381C),
    tertiary = Color(0xFF00796B),
    onTertiary = Color.White,
    background = GreenLightBackground,
    onBackground = GreenLightOnSurface,
    surface = GreenLightSurface,
    onSurface = GreenLightOnSurface,
    surfaceVariant = GreenLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF3C594B),
    outline = Color(0xFFB3DBC7),
    outlineVariant = Color(0xFFD2EFE0),
    error = Color(0xFFD32F2F),
    onError = Color.White
)

@Composable
fun NeonFallsTheme(
    palette: NeonThemePalette = NeonThemePalette.PURPLE_NEON,
    appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.AUTOMATIC,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (appearanceMode) {
        ThemeAppearanceMode.AUTOMATIC -> systemDark
        ThemeAppearanceMode.DARK_ALWAYS -> true
        ThemeAppearanceMode.LIGHT_NEON -> false
    }

    val colorScheme = when (palette) {
        NeonThemePalette.PURPLE_NEON -> if (useDark) PurpleNeonDarkScheme else PurpleNeonLightScheme
        NeonThemePalette.GREEN_NEON -> if (useDark) GreenNeonDarkScheme else GreenNeonLightScheme
    }

    val accents = when (palette) {
        NeonThemePalette.PURPLE_NEON -> NeonAccentTokens(
            glowPrimary = if (useDark) NeonPurplePrimary else PurpleLightPrimary,
            glowSecondary = if (useDark) NeonMagentaSecondary else PurpleLightSecondary,
            glowTertiary = if (useDark) NeonVioletTertiary else Color(0xFF6B42E8),
            cardBorder = if (useDark) Color(0x55B83BFF) else Color(0x447B11D9),
            glassSurface = if (useDark) Color(0xDD110F1E) else Color(0xEEFFFFFF),
            isDark = useDark,
            palette = palette,
            defaultAlbumArtRes = R.drawable.img_album_default_art_1797877083320
        )
        NeonThemePalette.GREEN_NEON -> NeonAccentTokens(
            glowPrimary = if (useDark) NeonGreenPrimary else GreenLightPrimary,
            glowSecondary = if (useDark) NeonLimeSecondary else GreenLightSecondary,
            glowTertiary = if (useDark) NeonMintTertiary else Color(0xFF009688),
            cardBorder = if (useDark) Color(0x5500FF87) else Color(0x44008748),
            glassSurface = if (useDark) Color(0xDD0B1510) else Color(0xEEFFFFFF),
            isDark = useDark,
            palette = palette,
            defaultAlbumArtRes = R.drawable.img_album_green_art_1797877103711
        )
    }

    CompositionLocalProvider(LocalNeonAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NeonFallsTypography,
            content = content
        )
    }
}
