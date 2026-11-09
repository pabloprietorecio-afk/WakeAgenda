package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.tr
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.Cyan
import com.wakeagenda.app.ui.theme.InkSoft
import com.wakeagenda.app.ui.theme.Violet

/** Icono, color y nombre del tiempo para un código WMO de Open-Meteo. */
data class WeatherVisual(val icon: ImageVector, val tint: Color, val label: String)

fun weatherVisual(code: Int): WeatherVisual = when (code) {
    0 -> WeatherVisual(Icons.Rounded.WbSunny, Amber, tr("Despejado", "Clear", "Dégagé", "Klar", "Sereno", "晴れ"))
    1, 2 -> WeatherVisual(Icons.Rounded.WbCloudy, Amber, tr("Poco nuboso", "Partly cloudy", "Peu nuageux", "Teils bewölkt", "Poco nuvoloso", "晴れ時々くもり"))
    3 -> WeatherVisual(Icons.Rounded.Cloud, InkSoft, tr("Nublado", "Cloudy", "Nuageux", "Bewölkt", "Nuvoloso", "くもり"))
    45, 48 -> WeatherVisual(Icons.Rounded.Cloud, InkSoft, tr("Niebla", "Fog", "Brouillard", "Nebel", "Nebbia", "霧"))
    in 51..67, in 80..82 -> WeatherVisual(Icons.Rounded.Opacity, Blue, tr("Lluvia", "Rain", "Pluie", "Regen", "Pioggia", "降水"))
    in 71..77, 85, 86 -> WeatherVisual(Icons.Rounded.AcUnit, Cyan, tr("Nieve", "Snow", "Neige", "Schnee", "Neve", "雪"))
    95, 96, 99 -> WeatherVisual(Icons.Rounded.FlashOn, Violet, tr("Tormenta", "Thunderstorm", "Orage", "Gewitter", "Temporale", "雷雨"))
    else -> WeatherVisual(Icons.Rounded.WbCloudy, InkSoft, tr("Variable", "Changeable", "Variable", "Wechselhaft", "Variabile", "変わりやすい天気"))
}

/**
 * Icono del tiempo con la temperatura prevista («☀ 17°»). No dibuja nada si no hay datos.
 * [iconSize] grande para la ficha del evento, pequeño para listas.
 */
@Composable
fun WeatherBadge(
    code: Int?,
    tempC: Int?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    big: Boolean = false,
) {
    if (code == null) return
    val visual = weatherVisual(code)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            visual.icon,
            contentDescription = visual.label,
            tint = visual.tint,
            modifier = Modifier.size(iconSize),
        )
        if (tempC != null) {
            Spacer(Modifier.width(4.dp))
            Text(
                "$tempC°",
                style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
