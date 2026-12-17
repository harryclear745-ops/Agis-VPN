package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val AegisDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF00232C),
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = Color(0xFFB3F0FF),
    secondary = EmeraldVerified,
    onSecondary = Color(0xFF00291B),
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = Color(0xFF9DFCE0),
    tertiary = AmberPending,
    onTertiary = Color(0xFF2B1C00),
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = Color(0xFFFFDF9E),
    error = CoralError,
    onError = Color(0xFF3A000A),
    errorContainer = CoralContainer,
    onErrorContainer = Color(0xFFFFD9DD),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1A2B3C)
)

private val AegisLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = Color(0xFFD2F3FC),
    onPrimaryContainer = Color(0xFF002D3A),
    secondary = Color(0xFF00875A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F9EB),
    onSecondaryContainer = Color(0xFF00291B),
    tertiary = Color(0xFFB36B00),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = Color(0xFFC8D7E5)
)

val AegisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AegisVpnTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AegisDarkColorScheme else AegisLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AegisTypography,
        shapes = AegisShapes,
        content = content
    )
}
