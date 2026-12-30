package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ResetDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = ObsidianBackground,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = TextPrimary,
    secondary = SoftIndigo,
    onSecondary = ObsidianBackground,
    secondaryContainer = CharcoalSurfaceHighest,
    onSecondaryContainer = TextPrimary,
    tertiary = RestrainedGreen,
    onTertiary = ObsidianBackground,
    tertiaryContainer = RestrainedGreenContainer,
    onTertiaryContainer = RestrainedGreen,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurfaceHigh,
    surfaceContainerHigh = CharcoalSurfaceHighest,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = SoftCoral,
    onError = ObsidianBackground,
)

val ResetShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ResetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ResetDarkColorScheme,
        typography = ResetTypography,
        shapes = ResetShapes,
        content = content,
    )
}
