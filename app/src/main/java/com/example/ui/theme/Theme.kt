package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class FolioExtraColors(
    val positive: Color,
    val positiveContainer: Color,
    val negative: Color,
    val negativeContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val warning: Color,
    val isDark: Boolean,
)

private val DarkExtraColors = FolioExtraColors(
    positive = EmeraldMint,
    positiveContainer = EmeraldDeep,
    negative = CoralSoft,
    negativeContainer = CoralContainer,
    gold = ChampagneGold,
    goldContainer = ChampagneContainer,
    warning = AmberWarm,
    isDark = true,
)

private val LightExtraColors = FolioExtraColors(
    positive = ForestEmerald,
    positiveContainer = ForestContainer,
    negative = CrimsonSoft,
    negativeContainer = CrimsonContainer,
    gold = BronzeGold,
    goldContainer = BronzeContainer,
    warning = Color(0xFFB37417),
    isDark = false,
)

val LocalFolioColors = staticCompositionLocalOf { DarkExtraColors }

private val FolioDarkColorScheme = darkColorScheme(
    primary = EmeraldMint,
    onPrimary = EmeraldInk,
    primaryContainer = EmeraldDeep,
    onPrimaryContainer = WarmIvory,
    secondary = ChampagneGold,
    onSecondary = Color(0xFF2B1F06),
    secondaryContainer = ChampagneContainer,
    onSecondaryContainer = WarmIvory,
    tertiary = CoralSoft,
    onTertiary = Color(0xFF2E0D0B),
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = WarmIvory,
    background = ObsidianBg,
    onBackground = WarmIvory,
    surface = ObsidianBg,
    onSurface = WarmIvory,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = SageMuted,
    surfaceContainerLowest = Color(0xFF070C0A),
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceMid,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = Color(0xFF243B32),
    outline = OutlineSubtle,
    outlineVariant = Color(0xFF1A2D26),
    error = CoralSoft,
    onError = Color(0xFF2E0D0B),
    errorContainer = CoralContainer,
    onErrorContainer = WarmIvory,
)

private val FolioLightColorScheme = lightColorScheme(
    primary = ForestEmerald,
    onPrimary = Color.White,
    primaryContainer = ForestContainer,
    onPrimaryContainer = Color(0xFF062C20),
    secondary = BronzeGold,
    onSecondary = Color.White,
    secondaryContainer = BronzeContainer,
    onSecondaryContainer = Color(0xFF332307),
    tertiary = CrimsonSoft,
    onTertiary = Color.White,
    tertiaryContainer = CrimsonContainer,
    onTertiaryContainer = Color(0xFF47120F),
    background = PaperBg,
    onBackground = LedgerInk,
    surface = PaperBg,
    onSurface = LedgerInk,
    surfaceVariant = PaperHigh,
    onSurfaceVariant = LedgerMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PaperCard,
    surfaceContainer = PaperMid,
    surfaceContainerHigh = PaperHigh,
    surfaceContainerHighest = Color(0xFFD5CEBF),
    outline = PaperOutline,
    outlineVariant = Color(0xFFE5DFD3),
    error = CrimsonSoft,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFF47120F),
)

private val FolioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FolioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) FolioDarkColorScheme else FolioLightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalFolioColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content,
        )
    }
}

object FolioColors {
    val current: FolioExtraColors
        @Composable get() = LocalFolioColors.current
}
