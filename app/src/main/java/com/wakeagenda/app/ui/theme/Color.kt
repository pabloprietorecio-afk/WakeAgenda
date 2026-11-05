package com.wakeagenda.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** true cuando la app se muestra con el tema oscuro (lo provee [WakeAgendaTheme]). */
val LocalDarkTheme = staticCompositionLocalOf { false }

// --- Tema claro, según las pantallas de referencia del proyecto ---
val Ink = Color(0xFF1B2540)
val InkSoft = Color(0xFF66728C)
val SkyBg = Color(0xFFF1F7FF)
val WarmBg = Color(0xFFFFF8F1)
val Outline = Color(0xFFD9E3F2)
val SurfaceTint = Color(0xFFEAF1FB)

/**
 * Color de acento de cada tema. Los nombres «Orange…» se conservan porque el tema original es naranja;
 * en los demás temas estos mismos nombres devuelven el acento del tema activo.
 */
data class AccentPalette(
    val accent: Color,
    val light: Color,
    val deep: Color,
    val softLight: Color,
    val softDark: Color,
) {
    companion object {
        val Orange = AccentPalette(Color(0xFFFF7A1A), Color(0xFFFF9A2E), Color(0xFFFF5E1A), Color(0xFFFFEBD9), Color(0xFF3A2416))
        val Ocean = AccentPalette(Color(0xFF0E8FB5), Color(0xFF2BB3D6), Color(0xFF0A6F90), Color(0xFFD9F1F8), Color(0xFF123547))
        val Forest = AccentPalette(Color(0xFF2E9E5B), Color(0xFF4CBF7A), Color(0xFF1F7A44), Color(0xFFDDF3E4), Color(0xFF173528))
        val Sunset = AccentPalette(Color(0xFFE8467C), Color(0xFFF06D97), Color(0xFFC92F63), Color(0xFFFFE1EA), Color(0xFF3E2030))
        val Midnight = AccentPalette(Color(0xFF8B5CF6), Color(0xFFA78BFA), Color(0xFF6D3FD9), Color(0xFFEDE7FF), Color(0xFF241B45))
        // Arena: terracota sobre tonos de papel cálido (el texto blanco de los botones sigue leyéndose bien).
        val Sand = AccentPalette(Color(0xFFA4492A), Color(0xFFC0643C), Color(0xFF833A20), Color(0xFFF5E2D4), Color(0xFF3A2016))
        // Dorado: oro viejo sobre negro cálido; lo bastante oscuro para que el texto blanco contraste.
        val Gold = AccentPalette(Color(0xFFA0731F), Color(0xFFB98A2C), Color(0xFF85601A), Color(0xFFF6EBD0), Color(0xFF3A2E14))
    }
}

val LocalAccent = staticCompositionLocalOf { AccentPalette.Orange }

val Orange: Color @Composable @ReadOnlyComposable get() = LocalAccent.current.accent
val OrangeLight: Color @Composable @ReadOnlyComposable get() = LocalAccent.current.light
val OrangeDeep: Color @Composable @ReadOnlyComposable get() = LocalAccent.current.deep

val Blue = Color(0xFF2F7BF5)
val BlueLight = Color(0xFF2F8BFF)
val BlueViolet = Color(0xFF6A5CFF)

val Violet = Color(0xFF7C5CFA)
val Pink = Color(0xFFF0527A)
val Green = Color(0xFF22A559)
val Amber = Color(0xFFF2A100)
val Cyan = Color(0xFF1D9BC4)

val SuccessGreen = Color(0xFF22C55E)
val ErrorRed = Color(0xFFE5484D)

// Tonos «suaves» (fondos de tarjetas e iconos) en versión clara...
internal val BlueSoftLight = Color(0xFFDDEBFF)
internal val VioletSoftLight = Color(0xFFEDE7FF)
internal val PinkSoftLight = Color(0xFFFFE6EC)
internal val GreenSoftLight = Color(0xFFE2F6E8)
internal val AmberSoftLight = Color(0xFFFFF0CC)
internal val CyanSoftLight = Color(0xFFDDF3FA)

// ... y oscura: tintes profundos que mantienen el matiz sin deslumbrar.
private val BlueSoftDark = Color(0xFF16294A)
private val VioletSoftDark = Color(0xFF28214D)
private val PinkSoftDark = Color(0xFF3E2030)
private val GreenSoftDark = Color(0xFF173528)
private val AmberSoftDark = Color(0xFF3B2F12)
private val CyanSoftDark = Color(0xFF123547)

val OrangeSoft: Color @Composable @ReadOnlyComposable get() = LocalAccent.current.let { if (LocalDarkTheme.current) it.softDark else it.softLight }
val BlueSoft: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) BlueSoftDark else BlueSoftLight
val VioletSoft: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) VioletSoftDark else VioletSoftLight
val PinkSoft: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) PinkSoftDark else PinkSoftLight
val GreenSoft: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) GreenSoftDark else GreenSoftLight
val AmberSoft: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) AmberSoftDark else AmberSoftLight
val CyanSoft: Color @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) CyanSoftDark else CyanSoftLight

// --- Tema oscuro (según las referencias oscuras del proyecto) ---
val DarkBg = Color(0xFF0A0F1E)
val DarkSurface = Color(0xFF121A30)
val DarkSurfaceVariant = Color(0xFF1B2540)
val DarkInk = Color(0xFFEDEFF7)
val DarkInkSoft = Color(0xFFA9B1C7)
val DarkOutline = Color(0xFF2A3558)
