package com.wakeagenda.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = DeepBlue,
    onPrimary = LightSurface,
    primaryContainer = DeepBlueContainer,
    onPrimaryContainer = DeepBlue,
    secondary = Emerald,
    onSecondary = LightSurface,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = Emerald,
    tertiary = ActionOrange,
    onTertiary = LightSurface,
    tertiaryContainer = ActionOrangeContainer,
    onTertiaryContainer = ActionOrange,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurface,
    error = ErrorRed,
)

private val DarkColors = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = DarkBackground,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = DarkOnSurface,
    secondary = SoftViolet,
    onSecondary = DarkBackground,
    secondaryContainer = SoftVioletContainer,
    onSecondaryContainer = DarkOnSurface,
    tertiary = DarkOrange,
    onTertiary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurface,
    error = ErrorRed,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

@Composable
fun WakeAgendaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
