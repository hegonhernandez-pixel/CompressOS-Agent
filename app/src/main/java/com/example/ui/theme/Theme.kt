package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF002026),
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = Color(0xFFA8F5FF),
    secondary = SoftCyan,
    onSecondary = Color(0xFF05242B),
    secondaryContainer = StudioSurfaceElevated,
    onSecondaryContainer = Color(0xFFD5F6FF),
    tertiary = CoralPulse,
    onTertiary = Color.White,
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = Color(0xFFFFD9DB),
    background = StudioMidnight,
    onBackground = Color(0xFFEAF2F8),
    surface = StudioSurface,
    onSurface = Color(0xFFEAF2F8),
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = Color(0xFF9EB3C7),
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    outline = StudioOutline,
    error = CoralPulse,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0F4FB),
    onPrimaryContainer = Color(0xFF002026),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceElevated,
    onSecondaryContainer = Color(0xFF0F2936),
    tertiary = LightCoral,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD9),
    onTertiaryContainer = Color(0xFF410006),
    background = LightBackground,
    onBackground = Color(0xFF0E1B26),
    surface = LightSurface,
    onSurface = Color(0xFF0E1B26),
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = Color(0xFF4A6073),
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = Color(0xFFDDE7EF),
    outline = LightOutline,
    error = LightCoral,
    onError = Color.White
)

private val CompressoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CompressoVoiceTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CompressoShapes,
        content = content
    )
}
