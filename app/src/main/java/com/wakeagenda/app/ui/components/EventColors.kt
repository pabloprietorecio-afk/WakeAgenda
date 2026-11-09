package com.wakeagenda.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.LocalDarkTheme

/** Colores que se pueden dar a un evento (además del de su categoría), planos y con buen contraste en los dos temas. */
object EventColors {
    data class Swatch(val argb: Int, val name: () -> String)

    val swatches: List<Swatch> = listOf(
        Swatch(0xFFE5484D.toInt()) { tr("Tomate", "Tomato", "Tomate", "Tomate", "Pomodoro", "トマト") },
        Swatch(0xFFF0527A.toInt()) { tr("Frambuesa", "Raspberry", "Framboise", "Himbeere", "Lampone", "ラズベリー") },
        Swatch(0xFFFF7A1A.toInt()) { tr("Mandarina", "Tangerine", "Mandarine", "Mandarine", "Mandarino", "みかん") },
        Swatch(0xFFF2A100.toInt()) { tr("Plátano", "Banana", "Banane", "Banane", "Banana", "バナナ") },
        Swatch(0xFF22A559.toInt()) { tr("Albahaca", "Basil", "Basilic", "Basilikum", "Basilico", "バジル") },
        Swatch(0xFF1D9BC4.toInt()) { tr("Pavo real", "Peacock", "Paon", "Pfau", "Pavone", "ピーコック") },
        Swatch(0xFF2F7BF5.toInt()) { tr("Arándano", "Blueberry", "Myrtille", "Heidelbeere", "Mirtillo", "ブルーベリー") },
        Swatch(0xFF7C5CFA.toInt()) { tr("Lavanda", "Lavender", "Lavande", "Lavendel", "Lavanda", "ラベンダー") },
        Swatch(0xFF8E44AD.toInt()) { tr("Uva", "Grape", "Raisin", "Traube", "Uva", "ぶどう") },
        Swatch(0xFF6B7280.toInt()) { tr("Grafito", "Graphite", "Graphite", "Graphit", "Grafite", "グラファイト") },
    )
}

/** Color del evento: el elegido o, si no hay, el de su categoría. */
@Composable
fun Event.accentColor(): Color = colorArgb?.let { Color(it) } ?: category.style().accent

/** Estilo (icono, fondo suave y color) de un evento, respetando su color propio. */
@Composable
fun Event.eventStyle(): CategoryStyle {
    val base = category.style()
    val custom = colorArgb ?: return base
    val accent = Color(custom)
    return CategoryStyle(base.icon, softOf(accent), accent)
}

/** Fondo suave a partir de un color: opaco (para que las franjas de varios días no dejen ver costuras). */
@Composable
fun softOf(accent: Color): Color {
    val dark = LocalDarkTheme.current
    return accent.copy(alpha = if (dark) 0.32f else 0.18f).compositeOver(if (dark) Color(0xFF141A2B) else Color.White)
}

/** Texto legible sobre una franja del color [accent]. */
fun onAccent(accent: Color): Color {
    val argb = accent.toArgb()
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
    return if (luminance > 0.62f) Color(0xFF1B2440) else Color.White
}
