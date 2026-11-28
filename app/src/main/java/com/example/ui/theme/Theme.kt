package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class TitanExtendedColors(
    val profit: Color = EmeraldLive,
    val profitContainer: Color = EmeraldContainer,
    val loss: Color = CrimsonLoss,
    val lossContainer: Color = CrimsonContainer,
    val gold: Color = TitanGold,
    val goldSoft: Color = TitanGoldSoft,
    val goldContainer: Color = TitanGoldContainer,
    val feedCyan: Color = CyanFeed,
    val cardBorder: Color = CarbonCardBorder,
    val surfaceDeep: Color = ObsidianDeep,
    val surfaceElevated: Color = CarbonElevated,
    val textMuted: Color = TextMuted,
)

val LocalTitanColors = staticCompositionLocalOf { TitanExtendedColors() }

private val TitanDarkColorScheme = darkColorScheme(
    primary = TitanGold,
    onPrimary = ObsidianDeep,
    primaryContainer = TitanGoldContainer,
    onPrimaryContainer = TitanGoldSoft,
    secondary = EmeraldLive,
    onSecondary = ObsidianDeep,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldLive,
    tertiary = CyanFeed,
    onTertiary = ObsidianDeep,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    outline = CarbonCardBorder,
    outlineVariant = CarbonCardBorder,
    error = CrimsonLoss,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonLoss,
)

private val TitanShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TitanXTheme(
    content: @Composable () -> Unit
) {
    val extended = TitanExtendedColors()
    CompositionLocalProvider(LocalTitanColors provides extended) {
        MaterialTheme(
            colorScheme = TitanDarkColorScheme,
            typography = TitanTypography,
            shapes = TitanShapes,
            content = content
        )
    }
}

object TitanTheme {
    val colors: TitanExtendedColors
        @Composable get() = LocalTitanColors.current
}
