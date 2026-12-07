package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StickSprintDarkColorScheme = darkColorScheme(
    primary = NeonLime,
    onPrimary = NeonLimeDark,
    primaryContainer = NeonLimeContainer,
    onPrimaryContainer = NeonLime,
    secondary = CyberCyan,
    onSecondary = CyberCyanDark,
    secondaryContainer = CyberCyanContainer,
    onSecondaryContainer = CyberCyan,
    tertiary = SolarCoral,
    onTertiary = SolarCoralDark,
    background = NightBg,
    onBackground = TextPrimary,
    surface = NightSurface,
    onSurface = TextPrimary,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = NightSurfaceHigh,
    outline = OutlineSubtle,
    error = ErrorRed,
    onError = Color.White,
)

private val StickSprintLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    secondary = LightSecondary,
    onSecondary = Color.White,
    tertiary = LightTertiary,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = NightBg,
    surface = LightSurface,
    onSurface = NightBg,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF445275),
    outline = Color(0xFFC7D2EB),
    error = ErrorRed,
    onError = Color.White,
)

val StickSprintShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun StickSprintTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) StickSprintDarkColorScheme else StickSprintLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StickSprintTypography,
        shapes = StickSprintShapes,
        content = content,
    )
}
