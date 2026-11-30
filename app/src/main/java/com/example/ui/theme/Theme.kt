package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    DARK("Obsidian Dark"),
    LIGHT("Pearl Light"),
    SYSTEM("System Default")
}

data class SaMiRThemeExtras(
    val glassSurface: Color,
    val glassBorder: Color,
    val accentGlow: Color,
    val subtleText: Color,
    val isDark: Boolean
)

val LocalSaMiRThemeExtras = staticCompositionLocalOf {
    SaMiRThemeExtras(
        glassSurface = ObsidianGlass,
        glassBorder = ObsidianStroke,
        accentGlow = EmeraldGlow,
        subtleText = ObsidianTextSecondary,
        isDark = true
    )
}

private val SaMiRShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun glassBorderStroke(): BorderStroke =
    BorderStroke(1.dp, LocalSaMiRThemeExtras.current.glassBorder)

@Composable
fun SaMiRTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.EMERALD,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentPreset.primary,
            onPrimary = Color(0xFF04140D),
            primaryContainer = accentPreset.containerDark,
            onPrimaryContainer = Color(0xFFD1FAE5),
            secondary = CyanPulse,
            onSecondary = Color(0xFF041A21),
            secondaryContainer = CyanContainer,
            onSecondaryContainer = Color(0xFFCFFAFE),
            tertiary = AmberGold,
            onTertiary = Color(0xFF1F1400),
            background = ObsidianCanvas,
            onBackground = ObsidianTextPrimary,
            surface = ObsidianSurface,
            onSurface = ObsidianTextPrimary,
            surfaceVariant = ObsidianCard,
            onSurfaceVariant = ObsidianTextSecondary,
            surfaceContainer = ObsidianCard,
            surfaceContainerHigh = ObsidianCardElevated,
            outline = ObsidianStroke,
            outlineVariant = Color(0xFF1B2531),
            error = CoralRed,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accentPreset.primary,
            onPrimary = Color.White,
            primaryContainer = accentPreset.primary.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF064E3B),
            secondary = CyanPulse,
            onSecondary = Color.White,
            secondaryContainer = CyanPulse.copy(alpha = 0.14f),
            onSecondaryContainer = Color(0xFF164E63),
            tertiary = AmberGold,
            background = PearlCanvas,
            onBackground = PearlTextPrimary,
            surface = PearlSurface,
            onSurface = PearlTextPrimary,
            surfaceVariant = PearlCard,
            onSurfaceVariant = PearlTextSecondary,
            surfaceContainer = PearlCard,
            surfaceContainerHigh = Color(0xFFE2E8F0),
            outline = PearlStroke,
            outlineVariant = Color(0xFFE2E8F0),
            error = CoralRed,
            onError = Color.White
        )
    }

    val extras = if (isDark) {
        SaMiRThemeExtras(
            glassSurface = ObsidianGlass,
            glassBorder = ObsidianStroke,
            accentGlow = accentPreset.glow,
            subtleText = ObsidianTextSecondary,
            isDark = true
        )
    } else {
        SaMiRThemeExtras(
            glassSurface = PearlSurface.copy(alpha = 0.92f),
            glassBorder = PearlStroke,
            accentGlow = accentPreset.primary,
            subtleText = PearlTextSecondary,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalSaMiRThemeExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = samirTypography(fontScale),
            shapes = SaMiRShapes,
            content = content
        )
    }
}
