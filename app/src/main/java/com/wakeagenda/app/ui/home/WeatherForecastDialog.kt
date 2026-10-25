package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.WeatherScene
import com.wakeagenda.app.ui.components.sceneColors
import com.wakeagenda.app.ui.components.skyKindFor
import com.wakeagenda.app.ui.components.weatherVisual
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.Cyan
import com.wakeagenda.app.weather.DayForecast
import com.wakeagenda.app.weather.WeekForecast
import com.wakeagenda.app.weather.WeekForecastParser
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

sealed interface ForecastState {
    data object Loading : ForecastState
    data object NoCity : ForecastState
    data object Failed : ForecastState
    data class Ready(val city: String, val data: WeekForecast, val located: Boolean = false) : ForecastState
}

private val es: Locale get() = com.wakeagenda.app.i18n.appLocale()

/** Icono del tiempo; de noche el cielo despejado o casi despejado se muestra como luna. */
fun weatherIconFor(code: Int, isDay: Boolean): ImageVector =
    if (!isDay && code in 0..1) Icons.Rounded.NightsStay else weatherVisual(code).icon

fun weatherIconTint(code: Int, isDay: Boolean): Color =
    if (!isDay && code in 0..1) Color(0xFF9AA5E8) else weatherVisual(code).tint

@Composable
fun WeatherForecastDialog(state: ForecastState, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard(contentPadding = 0.dp) {
            Column(Modifier.fillMaxWidth()) {
                when (state) {
                    ForecastState.Loading -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    ForecastState.NoCity -> Message(tr(
                        "Permite la ubicación o elige tu ciudad en «Más → Mi ciudad» y te mostraré la previsión del tiempo.",
                        "Allow location or choose your city in “More → My city” and I will show you the weather forecast.",
                        "Autorise la localisation ou choisis ta ville dans «\u00A0Plus → Ma ville\u00A0» et je te montrerai la météo.",
                        "Erlaube den Standortzugriff oder wähle deine Stadt unter „Mehr → Meine Stadt“, dann zeige ich dir die Wettervorhersage.",
                        "Consenti la posizione o scegli la tua città in «Altro → La mia città» e ti mostrerò le previsioni del tempo.",
                    ))
                    ForecastState.Failed -> Message(tr(
                        "No he podido consultar el tiempo. Comprueba tu conexión e inténtalo de nuevo.",
                        "Could not check the weather. Check your connection and try again.",
                        "Impossible de consulter la météo. Vérifie ta connexion et réessaie.",
                        "Das Wetter konnte nicht abgerufen werden. Prüfe deine Verbindung und versuche es erneut.",
                        "Impossibile controllare il meteo. Controlla la connessione e riprova.",
                    ))
                    is ForecastState.Ready -> ForecastContent(state)
                }
                Box(Modifier.padding(16.dp)) {
                    BigButton(tr(
                        "Cerrar",
                        "Close",
                        "Fermer",
                        "Schließen",
                        "Chiudi",
                    ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
    )
}

@Composable
private fun ForecastContent(state: ForecastState.Ready) {
    val data = state.data
    val today = data.days.firstOrNull()
    Column(
        Modifier
            .heightIn(max = 560.dp)
            .scrollWithBar(),
    ) {
        Hero(state.city, data, state.located)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            today?.let { WeatherForecastParserAdvice(it, data) }

            SectionTitle(tr("Próximas horas", "Next hours", "Prochaines heures", "Nächste Stunden", "Prossime ore"))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(data.hours) { h ->
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("%02d:00".format(h.time.hour), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(weatherIconFor(h.code, h.isDay), contentDescription = null, tint = weatherIconTint(h.code, h.isDay), modifier = Modifier.size(28.dp))
                        Text("${h.tempC}°", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (h.rainPct >= 10) "${h.rainPct}%" else " ",
                            style = MaterialTheme.typography.labelMedium,
                            color = Blue,
                        )
                    }
                }
            }

            if (today != null) {
                SectionTitle(tr("Hoy en detalle", "Today in detail", "Aujourd’hui en détail", "Heute im Detail", "Oggi nel dettaglio"))
                Details(today, data)
            }

            SectionTitle(tr("Próximos días", "Next days", "Jours suivants", "Nächste Tage", "Prossimi giorni"))
            val weekMin = data.days.minOf { it.minC }
            val weekMax = data.days.maxOf { it.maxC }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                data.days.forEachIndexed { index, day ->
                    DayRow(day, index, weekMin, weekMax)
                }
            }
            Text(
                (if (data.source.isBlank()) "" else tr(
                    "Datos: ${data.source}. ",
                    "Data: ${data.source}. ",
                    "Données\u00A0: ${data.source}. ",
                    "Daten: ${data.source}. ",
                    "Dati: ${data.source}. ",
                )) + tr(
                    "Previsión orientativa.",
                    "Approximate forecast.",
                    "Prévisions approximatives.",
                    "Ungefähre Vorhersage.",
                    "Previsioni approssimative.",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun WeatherForecastParserAdvice(today: DayForecast, data: WeekForecast) {
    val advice = WeekForecastParser.adviceFor(today, data.current) ?: return
    Text(
        advice,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Amber.copy(alpha = 0.18f))
            .padding(14.dp),
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Cabecera con la escena animada del tiempo de ahora y la temperatura grande. */
@Composable
private fun Hero(city: String, data: WeekForecast, located: Boolean) {
    val cur = data.current
    val kind = skyKindFor(cur.code)
    val night = !cur.isDay
    val scene = sceneColors(kind, night)
    val ink = if (scene.dark) Color.White else Color(0xFF1B2440)
    val today = data.days.firstOrNull()
    Box(Modifier.fillMaxWidth()) {
        WeatherScene(kind, night, LocalDate.now().monthValue in 9..11, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (located) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = tr(
                        "Tu ubicación",
                        "Your location",
                        "Ta position",
                        "Dein Standort",
                        "La tua posizione",
                    ), tint = ink.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(city, style = MaterialTheme.typography.titleMedium, color = ink.copy(alpha = 0.85f))
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("${cur.tempC}°", style = MaterialTheme.typography.displayLarge, fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.Bold, color = ink)
                    Text(weatherVisual(cur.code).label, style = MaterialTheme.typography.titleLarge, color = ink)
                    today?.let {
                        Text(tr(
                            "Máx ${it.maxC}° · Mín ${it.minC}°",
                            "Max ${it.maxC}° · Min ${it.minC}°",
                            "Max ${it.maxC}° · Min ${it.minC}°",
                            "Max ${it.maxC}° · Min ${it.minC}°",
                            "Max ${it.maxC}° · Min ${it.minC}°",
                        ), style = MaterialTheme.typography.titleMedium, color = ink.copy(alpha = 0.85f))
                    }
                }
                Icon(
                    weatherIconFor(cur.code, cur.isDay),
                    contentDescription = weatherVisual(cur.code).label,
                    tint = if (scene.dark) Color.White else weatherIconTint(cur.code, cur.isDay),
                    modifier = Modifier.size(72.dp),
                )
            }
        }
    }
}

@Composable
private fun Details(today: DayForecast, data: WeekForecast) {
    val cur = data.current
    val items = listOf(
        Triple(Icons.Rounded.Thermostat, tr("Sensación", "Feels like", "Ressenti", "Gefühlt", "Percepita"), "${cur.feelsC}°"),
        Triple(Icons.Rounded.WaterDrop, tr("Humedad", "Humidity", "Humidité", "Luftfeuchtigkeit", "Umidità"), "${cur.humidity}%"),
        Triple(Icons.Rounded.Air, tr("Viento", "Wind", "Vent", "Wind", "Vento"), "${cur.windKmh} km/h"),
        Triple(Icons.Rounded.WbSunny, tr("Índice UV", "UV index", "Indice UV", "UV-Index", "Indice UV"), "${today.uv}"),
        Triple(Icons.Rounded.WbTwilight, tr(
            "Amanece",
            "Sunrise",
            "Lever du soleil",
            "Sonnenaufgang",
            "Alba",
        ), today.sunrise?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "—"),
        Triple(Icons.Rounded.NightsStay, tr(
            "Anochece",
            "Sunset",
            "Coucher du soleil",
            "Sonnenuntergang",
            "Tramonto",
        ), today.sunset?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "—"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (icon, label, value) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(icon, contentDescription = null, tint = Amber, modifier = Modifier.size(22.dp))
                        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        if (today.rainMm >= 0.1) {
            Text(
                tr(
                    "Precipitación prevista hoy: ${"%.1f".format(es, today.rainMm)} mm",
                    "Expected rainfall today: ${"%.1f".format(es, today.rainMm)} mm",
                    "Précipitations prévues aujourd’hui\u00A0: ${"%.1f".format(es, today.rainMm)} mm",
                    "Erwarteter Niederschlag heute: ${"%.1f".format(es, today.rainMm)} mm",
                    "Precipitazioni previste oggi: ${"%.1f".format(es, today.rainMm)} mm",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayRow(day: DayForecast, index: Int, weekMin: Int, weekMax: Int) {
    val name = when (index) {
        0 -> tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi")
        1 -> tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani")
        else -> day.date.dayOfWeek.getDisplayName(TextStyle.FULL, es).replaceFirstChar { it.titlecase(es) }
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1.15f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(weatherVisual(day.code).label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Icon(weatherIconFor(day.code, true), contentDescription = null, tint = weatherIconTint(day.code, true), modifier = Modifier.size(30.dp))
        Text(
            if (day.rainPct >= 10) "${day.rainPct}%" else "",
            style = MaterialTheme.typography.labelLarge,
            color = Blue,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(44.dp),
        )
        Text("${day.minC}°", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(38.dp), textAlign = TextAlign.End)
        TempBar(day.minC, day.maxC, weekMin, weekMax, Modifier.padding(horizontal = 8.dp).width(64.dp).height(8.dp))
        Text("${day.maxC}°", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
    }
}

/** Barra del rango de temperaturas del día dentro del rango de toda la semana. */
@Composable
private fun TempBar(min: Int, max: Int, weekMin: Int, weekMax: Int, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Canvas(modifier) {
        val span = (weekMax - weekMin).coerceAtLeast(1).toFloat()
        val start = (min - weekMin) / span * size.width
        val end = ((max - weekMin) / span * size.width).coerceAtLeast(start + size.height)
        val radius = CornerRadius(size.height / 2f)
        drawRoundRect(track, Offset.Zero, size, radius)
        drawRoundRect(
            Brush.horizontalGradient(listOf(Cyan, Amber), startX = start, endX = end),
            Offset(start, 0f),
            Size((end - start).coerceAtMost(size.width - start), size.height),
            radius,
        )
    }
}
