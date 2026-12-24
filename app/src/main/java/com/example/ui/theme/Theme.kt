package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.example.data.IconShapeStyle
import com.example.data.NightModeOption
import com.example.data.PaletteStyle
import com.example.data.ThemePreferencesEntity

@Immutable
data class StudioUiTokens(
    val iconShape: IconShapeStyle = IconShapeStyle.SQUIRCLE,
    val compactLayout: Boolean = false,
    val secondaryAccent: Color = Color(0xFF6B8BFF),
    val tertiaryAccent: Color = Color(0xFF3FD0B0),
    val headerSurface: Color = DarkHeaderBase,
    val cardSurface: Color = DarkCardBase,
    val cardSurfaceElevated: Color = DarkCardHighBase,
    val isDark: Boolean = true
)

val LocalStudioTokens = staticCompositionLocalOf { StudioUiTokens() }

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SnapIDStudioTheme(
    preferences: ThemePreferencesEntity = ThemePreferencesEntity(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val nightMode = runCatching { NightModeOption.valueOf(preferences.nightMode) }
        .getOrDefault(NightModeOption.DARK)
    val baseDark = when (nightMode) {
        NightModeOption.DARK -> true
        NightModeOption.LIGHT -> false
        NightModeOption.SYSTEM -> systemDark
    }
    val useDark = if (preferences.invertColors) !baseDark else baseDark

    val iconShape = runCatching { IconShapeStyle.valueOf(preferences.iconShape) }
        .getOrDefault(IconShapeStyle.SQUIRCLE)
    val paletteStyle = runCatching { PaletteStyle.valueOf(preferences.paletteStyle) }
        .getOrDefault(PaletteStyle.TONAL_SPOT)

    val preset = PresetPalettes.find { it.id == preferences.paletteId } ?: PresetPalettes.first()
    val seedColor = when {
        preferences.emojiAsColorScheme -> EmojiColorMap[preferences.selectedEmoji] ?: preset.seed
        preferences.paletteId == "custom" -> Color(preferences.customSeedColorArgb)
        else -> preset.seed
    }

    val adjustedSeed = applyPaletteStyle(seedColor, paletteStyle)
    val secondaryAccent = adjustHue(adjustedSeed, if (paletteStyle == PaletteStyle.EXPRESSIVE) 125f else 90f)
    val tertiaryAccent = adjustHue(adjustedSeed, 45f)

    val colorScheme: ColorScheme = if (preferences.dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dyn = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (useDark && preferences.amoledMode) {
            dyn.copy(
                background = AmoledBlack,
                surface = AmoledBlack,
                surfaceContainerLowest = AmoledBlack,
                surfaceContainerLow = Color(0xFF0A0B0A),
                surfaceContainer = AmoledCard,
                surfaceContainerHigh = AmoledCardHigh
            )
        } else {
            dyn
        }
    } else {
        buildCustomColorScheme(
            seed = adjustedSeed,
            secondary = secondaryAccent,
            tertiary = tertiaryAccent,
            dark = useDark,
            amoled = preferences.amoledMode,
            contrast = preferences.contrastLevel.coerceIn(0f, 1f)
        )
    }

    val tokens = StudioUiTokens(
        iconShape = iconShape,
        compactLayout = preferences.compactLayout,
        secondaryAccent = colorScheme.secondary,
        tertiaryAccent = colorScheme.tertiary,
        headerSurface = if (useDark) {
            if (preferences.amoledMode) Color(0xFF0B0C0B) else lerp(DarkHeaderBase, colorScheme.primary, 0.05f)
        } else {
            lerp(Color(0xFFF0F2EB), colorScheme.primary, 0.08f)
        },
        cardSurface = colorScheme.surfaceContainer,
        cardSurfaceElevated = colorScheme.surfaceContainerHigh,
        isDark = useDark
    )

    CompositionLocalProvider(LocalStudioTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

private fun buildCustomColorScheme(
    seed: Color,
    secondary: Color,
    tertiary: Color,
    dark: Boolean,
    amoled: Boolean,
    contrast: Float
): ColorScheme {
    val cBoost = contrast * 0.16f
    return if (dark) {
        val bg = if (amoled) AmoledBlack else lerp(DarkBgBase, seed, 0.03f)
        val surf = if (amoled) AmoledBlack else lerp(DarkSurfaceBase, seed, 0.04f)
        val card = if (amoled) AmoledCard else lerp(DarkCardBase, seed, 0.05f)
        val cardHigh = if (amoled) AmoledCardHigh else lerp(DarkCardHighBase, seed, 0.07f)
        val primaryContainer = lerp(Color(0xFF283717), seed, 0.30f + cBoost * 0.5f)
        val onBg = lerp(CharcoalTextPrimary, Color.White, cBoost * 2.5f)
        val muted = lerp(CharcoalTextMuted, Color.White, cBoost * 1.4f)

        darkColorScheme(
            primary = lerp(seed, Color.White, cBoost * 0.6f),
            onPrimary = Color(0xFF152202),
            primaryContainer = primaryContainer,
            onPrimaryContainer = lerp(seed, Color.White, 0.72f),
            secondary = lerp(secondary, Color(0xFF8AA5FF), 0.35f),
            onSecondary = Color(0xFF0E1D45),
            secondaryContainer = lerp(Color(0xFF242D40), secondary, 0.25f),
            onSecondaryContainer = lerp(secondary, Color.White, 0.78f),
            tertiary = tertiary,
            onTertiary = Color(0xFF00322B),
            tertiaryContainer = lerp(Color(0xFF163834), tertiary, 0.28f),
            onTertiaryContainer = lerp(tertiary, Color.White, 0.78f),
            background = bg,
            onBackground = onBg,
            surface = surf,
            onSurface = onBg,
            surfaceVariant = cardHigh,
            onSurfaceVariant = muted,
            surfaceContainerLowest = if (amoled) AmoledBlack else lerp(Color(0xFF0E0F0D), seed, 0.02f),
            surfaceContainerLow = if (amoled) Color(0xFF0A0B0A) else lerp(Color(0xFF171815), seed, 0.03f),
            surfaceContainer = card,
            surfaceContainerHigh = cardHigh,
            surfaceContainerHighest = if (amoled) Color(0xFF222422) else lerp(Color(0xFF333730), seed, 0.08f),
            outline = lerp(Color(0xFF42473E), onBg, cBoost * 0.8f),
            outlineVariant = lerp(Color(0xFF2C302A), onBg, cBoost * 0.35f),
            error = Color(0xFFFF6B57),
            onError = Color(0xFF3C0800),
            errorContainer = ErrorTerracotta,
            onErrorContainer = Color(0xFFFFE5DB)
        )
    } else {
        val bg = lerp(Color(0xFFF6F7F2), seed, 0.04f)
        val card = lerp(Color(0xFFECEEE6), seed, 0.05f)
        val cardHigh = lerp(Color(0xFFE2E6DB), seed, 0.08f)
        val primary = lerp(seed, Color(0xFF1B3A00), 0.38f + cBoost)
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = lerp(seed, Color.White, 0.62f),
            onPrimaryContainer = Color(0xFF142800),
            secondary = lerp(secondary, Color(0xFF1A3778), 0.40f),
            onSecondary = Color.White,
            secondaryContainer = lerp(secondary, Color.White, 0.72f),
            onSecondaryContainer = Color(0xFF11234D),
            tertiary = lerp(tertiary, Color(0xFF004F45), 0.35f),
            onTertiary = Color.White,
            tertiaryContainer = lerp(tertiary, Color.White, 0.72f),
            onTertiaryContainer = Color(0xFF002620),
            background = bg,
            onBackground = Color(0xFF161814),
            surface = bg,
            onSurface = Color(0xFF161814),
            surfaceVariant = cardHigh,
            onSurfaceVariant = lerp(Color(0xFF4C5247), Color.Black, cBoost * 1.5f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF1F3EC),
            surfaceContainer = card,
            surfaceContainerHigh = cardHigh,
            surfaceContainerHighest = lerp(Color(0xFFD6DBD0), seed, 0.1f),
            outline = Color(0xFF757C6F),
            outlineVariant = Color(0xFFC8CEC2),
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    }
}

private fun applyPaletteStyle(color: Color, style: PaletteStyle): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    when (style) {
        PaletteStyle.TONAL_SPOT -> Unit
        PaletteStyle.VIBRANT -> hsl[1] = (hsl[1] * 1.25f).coerceIn(0f, 1f)
        PaletteStyle.EXPRESSIVE -> {
            hsl[0] = (hsl[0] + 20f) % 360f
            hsl[1] = (hsl[1] * 1.18f).coerceIn(0f, 1f)
        }
        PaletteStyle.NEUTRAL -> hsl[1] = (hsl[1] * 0.38f).coerceIn(0f, 0.45f)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun adjustHue(color: Color, deltaDegrees: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[0] = (hsl[0] + deltaDegrees + 360f) % 360f
    hsl[1] = hsl[1].coerceIn(0.35f, 0.85f)
    hsl[2] = hsl[2].coerceIn(0.55f, 0.78f)
    return Color(ColorUtils.HSLToColor(hsl))
}
