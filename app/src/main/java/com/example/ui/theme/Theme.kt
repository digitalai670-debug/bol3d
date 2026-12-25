package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BolDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = ElectricCyanDim,
    onPrimaryContainer = InkPrimary,
    secondary = ElectricViolet,
    onSecondary = OnViolet,
    secondaryContainer = ObsidianSurfaceVariant,
    onSecondaryContainer = InkPrimary,
    tertiary = LiveEmerald,
    onTertiary = OnCyan,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceVariant,
    surfaceContainerHighest = ObsidianBorder,
    outline = ObsidianBorder,
    outlineVariant = ObsidianSurfaceVariant,
    error = EndCallCoral,
    onError = InkPrimary,
)

private val BolShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun Bol3DTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BolDarkColorScheme,
        typography = BolTypography,
        shapes = BolShapes,
        content = content,
    )
}
