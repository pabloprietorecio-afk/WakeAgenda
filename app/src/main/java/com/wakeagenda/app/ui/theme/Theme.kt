package com.wakeagenda.app.ui.theme

import com.wakeagenda.app.i18n.tr
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
enum class ThemeMode(private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    SYSTEM("Automático (del sistema)", "Automatic (system)", "Automatique (système)", "Automatisch (System)", "Automatico (sistema)", "自動（システム）"),
    LIGHT("Claro", "Light", "Clair", "Hell", "Chiaro", "ライト"),
    DARK("Oscuro", "Dark", "Sombre", "Dunkel", "Scuro", "ダーク"),
    OCEAN("Océano", "Ocean", "Océan", "Ozean", "Oceano", "オーシャン"),
    FOREST("Bosque", "Forest", "Forêt", "Wald", "Foresta", "フォレスト"),
    SUNSET("Atardecer", "Sunset", "Coucher de soleil", "Sonnenuntergang", "Tramonto", "サンセット"),
    SAND("Arena", "Sand", "Sable", "Sand", "Sabbia", "サンド"),
    MIDNIGHT("Medianoche", "Midnight", "Minuit", "Mitternacht", "Mezzanotte", "ミッドナイト"),
    GOLD("Dorado", "Gold", "Doré", "Gold", "Oro", "ゴールド"),
    ;

    /** Nombre en el idioma activo (se calcula al pedirlo, no al cargar la clase). */
    val label: String get() = tr(es, en, fr, de, ita, ja)
}

/** Paleta de acento del tema elegido. */
fun ThemeMode.palette(): AccentPalette = when (this) {
    ThemeMode.OCEAN -> AccentPalette.Ocean
    ThemeMode.FOREST -> AccentPalette.Forest
    ThemeMode.SUNSET -> AccentPalette.Sunset
    ThemeMode.MIDNIGHT -> AccentPalette.Midnight
    ThemeMode.SAND -> AccentPalette.Sand
    ThemeMode.GOLD -> AccentPalette.Gold
    else -> AccentPalette.Orange
}

/** Fondos claros con matiz del tema (fondo, tinte de superficies, contorno). */
private fun lightColorsFor(mode: ThemeMode): ColorScheme {
    val p = mode.palette()
    val (bg, tint, outline) = when (mode) {
        ThemeMode.OCEAN -> Triple(Color(0xFFECF8FB), Color(0xFFDDEFF5), Color(0xFFC6E3EC))
        ThemeMode.FOREST -> Triple(Color(0xFFEFF8F1), Color(0xFFE0F0E5), Color(0xFFCBE3D2))
        ThemeMode.SUNSET -> Triple(Color(0xFFFFF1F5), Color(0xFFFCE3EA), Color(0xFFF3CBD6))
        ThemeMode.SAND -> Triple(Color(0xFFF6EFE3), Color(0xFFEDE3D1), Color(0xFFDFD0B8))
        else -> Triple(SkyBg, SurfaceTint, Outline)
    }
    val sand = mode == ThemeMode.SAND
    return LightColors.copy(
        primary = p.accent,
        primaryContainer = p.softLight,
        background = bg,
        surface = if (sand) Color(0xFFFFFBF4) else LightColors.surface,
        onBackground = if (sand) Color(0xFF2E241A) else LightColors.onBackground,
        onSurface = if (sand) Color(0xFF2E241A) else LightColors.onSurface,
        onSurfaceVariant = if (sand) Color(0xFF6E5E4C) else LightColors.onSurfaceVariant,
        surfaceVariant = tint,
        outline = outline,
    )
}

/** Medianoche: negro puro (ahorra batería en pantallas AMOLED) con acento violeta. */
private fun midnightColors(): ColorScheme = DarkColors.copy(
    primary = AccentPalette.Midnight.accent,
    primaryContainer = AccentPalette.Midnight.softDark,
    background = Color(0xFF000000),
    surface = Color(0xFF0C0C14),
    surfaceVariant = Color(0xFF171722),
    outline = Color(0xFF2B2B3D),
)

/** Dorado: negro cálido (como un espresso) con acento de oro viejo y textos marfil. */
private fun goldColors(): ColorScheme = DarkColors.copy(
    primary = AccentPalette.Gold.light,
    primaryContainer = AccentPalette.Gold.softDark,
    onPrimaryContainer = Color(0xFFF6EBD0),
    background = Color(0xFF110E0A),
    onBackground = Color(0xFFF3EADB),
    surface = Color(0xFF1B1611),
    onSurface = Color(0xFFF3EADB),
    surfaceVariant = Color(0xFF28211A),
    onSurfaceVariant = Color(0xFFC2B49F),
    outline = Color(0xFF3D3328),
)

private val LightColors = lightColorScheme(
    primary = AccentPalette.Orange.accent,
    onPrimary = Color.White,
    primaryContainer = AccentPalette.Orange.softLight,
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
    primary = AccentPalette.Orange.accent,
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

/** Tema elegido (para matizar el paisaje de fondo con sus colores). */
val LocalThemeMode = androidx.compose.runtime.staticCompositionLocalOf { ThemeMode.LIGHT }

/** Traduce la preferencia del usuario a claro/oscuro. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.MIDNIGHT, ThemeMode.GOLD -> true
    else -> false
}

@Composable
fun WakeAgendaTheme(
    darkTheme: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val scheme = when {
        themeMode == ThemeMode.MIDNIGHT -> midnightColors()
        themeMode == ThemeMode.GOLD -> goldColors()
        darkTheme -> DarkColors
        else -> lightColorsFor(themeMode)
    }
    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalAccent provides themeMode.palette(),
        LocalThemeMode provides themeMode,
    ) {
        MaterialTheme(
            colorScheme = scheme,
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
