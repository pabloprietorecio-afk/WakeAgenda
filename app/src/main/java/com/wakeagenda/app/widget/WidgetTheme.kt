package com.wakeagenda.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.glance.unit.ColorProvider
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.ui.theme.AccentPalette
import com.wakeagenda.app.ui.theme.ThemeMode
import com.wakeagenda.app.ui.theme.palette

/**
 * Colores de los widgets. Siguen el tema elegido en la app: en «Automático» cambian solos con el modo claro u oscuro
 * del móvil; con un tema fijo (claro, oscuro, océano…) se quedan en ese. El acento es el del tema (naranja por defecto).
 *
 * Todos los colores son opacos (las mezclas se calculan aquí): así el contraste es el previsto sobre cualquier fondo de
 * pantalla, y cada texto pasa el 4,5:1 sobre su fondo.
 */
class WidgetColors(
    val surface: ColorProvider,
    val tile: ColorProvider,
    val onSurface: ColorProvider,
    val onSurfaceSoft: ColorProvider,
    /** Texto de opciones ya descartadas (respuestas que no eligió). */
    val dim: ColorProvider,
    val accent: ColorProvider,
    val onAccent: ColorProvider,
    val accentSoft: ColorProvider,
    val accentText: ColorProvider,
    val blueSoft: ColorProvider,
    val blueText: ColorProvider,
    val violetSoft: ColorProvider,
    val violetText: ColorProvider,
    val rightSoft: ColorProvider,
    val rightText: ColorProvider,
    val wrongSoft: ColorProvider,
    val wrongText: ColorProvider,
    val sun: ColorProvider,
    private val categorySoft: (EventCategory, Int?) -> ColorProvider,
    private val categoryText: (EventCategory, Int?) -> ColorProvider,
) {
    /** Fondo suave e icono de la categoría (o del color propio del evento). */
    fun softFor(category: EventCategory, colorArgb: Int?): ColorProvider = categorySoft(category, colorArgb)
    fun iconFor(category: EventCategory, colorArgb: Int?): ColorProvider = categoryText(category, colorArgb)

    companion object {
        fun forMode(mode: ThemeMode): WidgetColors {
            val palette = mode.palette()
            val light = Tones.light(palette)
            val dark = Tones.dark(palette)
            return when (mode) {
                ThemeMode.SYSTEM -> build(light, dark)
                ThemeMode.DARK, ThemeMode.MIDNIGHT, ThemeMode.GOLD -> build(dark, dark)
                else -> build(light, light)
            }
        }

        private fun build(day: Tones, night: Tones): WidgetColors {
            fun pick(select: (Tones) -> Color): ColorProvider =
                if (day === night) ColorProvider(select(day)) else androidx.glance.color.ColorProvider(select(day), select(night))
            return WidgetColors(
                surface = pick { it.surface },
                tile = pick { it.tile },
                onSurface = pick { it.onSurface },
                onSurfaceSoft = pick { it.onSurfaceSoft },
                dim = pick { it.dim },
                accent = pick { it.accent },
                onAccent = pick { it.onAccent },
                accentSoft = pick { it.accentSoft },
                accentText = pick { it.accentText },
                blueSoft = pick { it.soft(Hues.BLUE) },
                blueText = pick { it.text(Hues.BLUE) },
                violetSoft = pick { it.soft(Hues.VIOLET) },
                violetText = pick { it.text(Hues.VIOLET) },
                rightSoft = pick { it.soft(Hues.GREEN) },
                rightText = pick { it.text(Hues.GREEN) },
                wrongSoft = pick { it.soft(Hues.PINK) },
                wrongText = pick { it.text(Hues.PINK) },
                sun = pick { it.text(Hues.AMBER) },
                categorySoft = { category, argb -> pick { it.soft(argb?.let(::Color) ?: Hues.of(category)) } },
                categoryText = { category, argb -> pick { it.text(argb?.let(::Color) ?: Hues.of(category)) } },
            )
        }
    }
}

/** Matices de las categorías (los mismos que en la agenda de la app). */
internal object Hues {
    val BLUE = Color(0xFF2F7BF5)
    val VIOLET = Color(0xFF7C5CFA)
    val PINK = Color(0xFFF0527A)
    val GREEN = Color(0xFF22A559)
    val AMBER = Color(0xFFF2A100)
    val CYAN = Color(0xFF1D9BC4)
    val ORANGE = Color(0xFFFF7A1A)

    fun of(category: EventCategory): Color = when (category) {
        EventCategory.PERSONAL -> BLUE
        EventCategory.WORK -> VIOLET
        EventCategory.HEALTH -> PINK
        EventCategory.TRAVEL -> ORANGE
        EventCategory.STUDIES -> CYAN
        EventCategory.FAMILY -> GREEN
        EventCategory.BIRTHDAY -> AMBER
        EventCategory.ANNIVERSARY -> PINK
    }
}

/** Tonos de un modo (claro u oscuro) para un acento. */
internal class Tones(
    val surface: Color,
    val tile: Color,
    val onSurface: Color,
    val onSurfaceSoft: Color,
    val dim: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val accentText: Color,
    private val darkMode: Boolean,
) {
    /** Fondo suave de un matiz: una mezcla opaca con la superficie. */
    fun soft(hue: Color): Color = lerp(surface, hue, if (darkMode) 0.20f else 0.14f)

    /** El matiz como texto o icono, aclarado (oscuro) u oscurecido (claro) hasta que se lea bien sobre su fondo suave. */
    fun text(hue: Color): Color = readableOn(soft(hue), hue, towardsLight = darkMode)

    companion object {
        private val NAVY = Color(0xFF0A1222)

        fun dark(palette: AccentPalette): Tones {
            val surface = Color(0xFF121A30)
            val (accent, onAccent) = solidAccent(palette.accent)
            return Tones(
                surface = surface,
                tile = Color(0xFF1B2540),
                onSurface = Color(0xFFEDEFF7),
                onSurfaceSoft = Color(0xFFA9B1C7),
                dim = Color(0xFF8C97AD),
                accent = accent,
                onAccent = onAccent,
                accentSoft = lerp(surface, palette.accent, 0.16f),
                accentText = readableOn(lerp(surface, palette.accent, 0.16f), palette.light, towardsLight = true),
                darkMode = true,
            )
        }

        fun light(palette: AccentPalette): Tones {
            val surface = Color(0xFFFFFFFF)
            val (accent, onAccent) = solidAccent(palette.accent)
            return Tones(
                surface = surface,
                tile = Color(0xFFF2F5FA),
                onSurface = Color(0xFF1B2540),
                onSurfaceSoft = Color(0xFF545F78),
                dim = Color(0xFF6B7489),
                accent = accent,
                onAccent = onAccent,
                accentSoft = lerp(surface, palette.accent, 0.12f),
                accentText = readableOn(lerp(surface, palette.accent, 0.12f), palette.deep, towardsLight = false),
                darkMode = false,
            )
        }

        /**
         * Acento para fondos sólidos (botones, alarma sonando) y su texto: azul marino o blanco, el que más contraste, y el
         * acento retocado lo justo para llegar a 4,5:1 (el dorado, por ejemplo, se queda un poco por debajo tal cual).
         */
        fun solidAccent(accent: Color): Pair<Color, Color> {
            val on = onColorFor(accent)
            val away = if (on == NAVY) Color.White else Color.Black
            var c = accent
            var step = 0
            while (contrast(on, c) < 4.5f && step < 20) {
                c = lerp(accent, away, (step + 1) * 0.04f)
                step++
            }
            return c to on
        }

        /** Texto sobre un color sólido: el azul marino de la app o blanco, el que más contraste. */
        fun onColorFor(background: Color): Color =
            if (contrast(NAVY, background) >= contrast(Color.White, background)) NAVY else Color.White

        /** [color] aclarado u oscurecido por pasos hasta llegar a 4,5:1 sobre [background]. */
        fun readableOn(background: Color, color: Color, towardsLight: Boolean): Color {
            val target = if (towardsLight) Color.White else Color.Black
            var c = color
            var step = 0
            while (contrast(c, background) < 4.5f && step < 20) {
                c = lerp(color, target, (step + 1) * 0.05f)
                step++
            }
            return c
        }

        fun contrast(a: Color, b: Color): Float {
            val la = a.luminance() + 0.05f
            val lb = b.luminance() + 0.05f
            return if (la > lb) la / lb else lb / la
        }
    }
}
