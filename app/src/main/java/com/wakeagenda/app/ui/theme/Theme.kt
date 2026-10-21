package com.wakeagenda.app.ui.theme

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Preferencia de tema del usuario. */
enum class ThemeMode(val label: String) {
    SYSTEM("Automático (del sistema)"),
    LIGHT("Claro"),
    DARK("Oscuro"),
}

private val LightColors = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    primaryContainer = OrangeSoftLight,
    onPrimaryContainer = Ink,
    secondary = Blue,
    onSecondary = Color.White,
    secondaryContainer = BlueSoftLight,
    onSecondaryContainer = Ink,
    tertiary = Violet,
    onTertiary = Color.White,
    tertiaryContainer = VioletSoftLight,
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
    primary = Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A2A10),
    onPrimaryContainer = DarkInk,
    secondary = BlueLight,
    onSecondary = Color.White,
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
    outline = DarkOutline,
    error = ErrorRed,
    onError = Color.White,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** Traduce la preferencia del usuario a claro/oscuro. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun WakeAgendaTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Ajusta los iconos de las barras del sistema al tema elegido (no solo al del sistema). */
@Composable
fun ComponentActivity.SyncSystemBars(dark: Boolean) {
    DisposableEffect(dark) {
        val style = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        onDispose { }
    }
}
