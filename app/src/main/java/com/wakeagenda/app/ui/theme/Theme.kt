package com.wakeagenda.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    primaryContainer = OrangeSoft,
    onPrimaryContainer = Ink,
    secondary = Blue,
    onSecondary = Color.White,
    secondaryContainer = BlueSoft,
    onSecondaryContainer = Ink,
    tertiary = Violet,
    onTertiary = Color.White,
    tertiaryContainer = VioletSoft,
    onTertiaryContainer = Ink,
    background = SkyBg,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = SurfaceTint,
    onSurfaceVariant = InkSoft,
    outline = Outline,
    error = ErrorRed,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = OrangeLight,
    onPrimary = DarkBg,
    primaryContainer = Color(0xFF4A2A10),
    onPrimaryContainer = DarkInk,
    secondary = BlueLight,
    onSecondary = DarkBg,
    secondaryContainer = Color(0xFF16305F),
    onSecondaryContainer = DarkInk,
    tertiary = Color(0xFFB8A4FF),
    onTertiary = DarkBg,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSoft,
    outline = Color(0xFF34406A),
    error = ErrorRed,
    onError = Color.White,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** Tema claro por defecto. El oscuro existe pero no se activa solo con el del sistema. */
@Composable
fun WakeAgendaTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
