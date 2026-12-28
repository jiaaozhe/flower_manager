package com.flowermanager.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val GardenLightColorScheme = lightColorScheme(
    primary = GardenColors.Primary,
    onPrimary = GardenColors.OnPrimary,
    primaryContainer = GardenColors.PrimarySoft,
    onPrimaryContainer = GardenColors.Primary,
    secondary = GardenColors.Water,
    onSecondary = GardenColors.OnPrimary,
    secondaryContainer = GardenColors.SurfaceSecondary,
    onSecondaryContainer = GardenColors.TextPrimary,
    tertiary = GardenColors.Fertilize,
    onTertiary = GardenColors.OnPrimary,
    tertiaryContainer = GardenColors.FertilizeSoft,
    onTertiaryContainer = GardenColors.Fertilize,
    background = GardenColors.Background,
    onBackground = GardenColors.TextPrimary,
    surface = GardenColors.Surface,
    onSurface = GardenColors.TextPrimary,
    surfaceVariant = GardenColors.SurfaceMuted,
    onSurfaceVariant = GardenColors.TextMuted,
    outline = GardenColors.InputBorder,
    outlineVariant = GardenColors.Border,
    error = GardenColors.Destructive,
    onError = GardenColors.OnDestructive,
    errorContainer = GardenColors.DestructiveSoft,
    onErrorContainer = GardenColors.Destructive,
)

private val GardenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun FlowerManagerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = GardenLightColorScheme,
        typography = GardenTypography,
        shapes = GardenShapes,
        content = content,
    )
}
