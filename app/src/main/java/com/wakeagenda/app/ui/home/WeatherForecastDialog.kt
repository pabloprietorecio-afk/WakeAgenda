package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import com.wakeagenda.app.weather.Place
import kotlinx.coroutines.delay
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
    /**
     * [chosen]: lugar elegido en la propia ventana para consultar otro sitio (no la ubicación del usuario).
     * [zone]: zona horaria del lugar si ahora su hora no es la del móvil (las horas de la previsión ya van en ella).
     */
    data class Ready(
        val city: String,
        val data: WeekForecast,
        val located: Boolean = false,
        val chosen: Boolean = false,
        val zone: java.time.ZoneId? = null,
    ) : ForecastState
}

private val es: Locale get() = com.wakeagenda.app.i18n.appLocale()

/** A partir de esta altitud se indica en la cabecera (explica por qué hace más frío que abajo). */
private const val MOUNTAIN_METERS = 1000

/** Icono del tiempo; de noche el cielo despejado o casi despejado se muestra como luna. */
fun weatherIconFor(code: Int, isDay: Boolean): ImageVector =
    if (!isDay && code in 0..1) Icons.Rounded.NightsStay else weatherVisual(code).icon

fun weatherIconTint(code: Int, isDay: Boolean): Color =
    if (!isDay && code in 0..1) Color(0xFF9AA5E8) else weatherVisual(code).tint

@Composable
fun WeatherForecastDialog(
    state: ForecastState,
    onDismiss: () -> Unit,
    onSearch: suspend (String) -> List<Place>,
    onChoosePlace: (Place?) -> Unit,
) {
    // Buscador para consultar el tiempo de otro lugar, dentro de la misma ventana.
    var picking by rememberSaveable { mutableStateOf(false) }
    val chosen = (state as? ForecastState.Ready)?.chosen == true
    Dialog(onDismissRequest = { if (picking) picking = false else onDismiss() }) {
        SoftCard(contentPadding = 0.dp) {
            Column(Modifier.fillMaxWidth()) {
                if (picking) {
                    PlacePicker(
                        onSearch = onSearch,
                        showMine = chosen,
                        onPick = { place ->
                            picking = false
                            onChoosePlace(place)
                        },
                    )
                } else {
                    when (state) {
                        ForecastState.Loading -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        ForecastState.NoCity -> {
                            Message(tr(
                                "Permite la ubicación o elige tu ciudad en «Más → Mi ciudad» y te mostraré la previsión del tiempo.",
                                "Allow location or choose your city in “More → My city” and I will show you the weather forecast.",
                                "Autorise la localisation ou choisis ta ville dans «\u00A0Plus → Ma ville\u00A0» et je te montrerai la météo.",
                                "Erlaube den Standortzugriff oder wähle deine Stadt unter „Mehr → Meine Stadt“, dann zeige ich dir die Wettervorhersage.",
                                "Consenti la posizione o scegli la tua città in «Altro → La mia città» e ti mostrerò le previsioni del tempo.",
                                "位置情報を許可するか、「その他 → 私の都市」で都市を選ぶと、天気予報を表示します。",
                            ))
                            OtherPlaceButton { picking = true }
                        }
                        ForecastState.Failed -> {
                            Message(tr(
                                "No he podido consultar el tiempo. Comprueba tu conexión e inténtalo de nuevo.",
                                "Could not check the weather. Check your connection and try again.",
                                "Impossible de consulter la météo. Vérifie ta connexion et réessaie.",
                                "Das Wetter konnte nicht abgerufen werden. Prüfe deine Verbindung und versuche es erneut.",
                                "Impossibile controllare il meteo. Controlla la connessione e riprova.",
                                "天気を確認できませんでした。接続を確認してもう一度お試しください。",
                            ))
                            OtherPlaceButton { picking = true }
                        }
                        is ForecastState.Ready -> ForecastContent(state, onPickPlace = { picking = true })
                    }
                }
                Box(Modifier.padding(16.dp)) {
                    if (picking) {
                        BigButton(tr(
                            "Volver",
                            "Back",
                            "Retour",
                            "Zurück",
                            "Indietro",
                            "戻る",
                        ), { picking = false }, Modifier.fillMaxWidth(), ButtonStyle.Soft, compact = true)
                    } else {
                        BigButton(tr(
                            "Cerrar",
                            "Close",
                            "Fermer",
                            "Schließen",
                            "Chiudi",
                            "閉じる",
                        ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun OtherPlaceButton(onClick: () -> Unit) {
    Box(Modifier.padding(horizontal = 16.dp)) {
        BigButton(
            tr(
                "Consultar otro lugar",
                "Check another place",
                "Consulter un autre lieu",
                "Anderen Ort abfragen",
                "Consulta un altro luogo",
                "別の場所を調べる",
            ),
            onClick,
            Modifier.fillMaxWidth(),
            ButtonStyle.Soft,
            icon = Icons.Rounded.Search,
            compact = true,
        )
    }
}

/**
 * Buscador de lugares para ver el tiempo de otro sitio: escribir y tocar un resultado. «Mi ubicación» vuelve al
 * tiempo de donde está el usuario (solo aparece si se estaba consultando otro lugar).
 */
@Composable
private fun PlacePicker(onSearch: suspend (String) -> List<Place>, showMine: Boolean, onPick: (Place?) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(text) {
        val query = text.trim()
        if (query.length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(350)
        results = onSearch(query)
        searching = false
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .scrollWithBar()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            tr(
                "¿Qué tiempo hace en…?",
                "What's the weather in…?",
                "Quel temps fait-il à…\u00A0?",
                "Wie ist das Wetter in …?",
                "Che tempo fa a…?",
                "どこの天気を調べますか？",
            ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(60) },
            label = { Text(tr("Ciudad o población", "City or town", "Ville ou village", "Stadt oder Ort", "Città o paese", "都市または町")) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        if (showMine) {
            BigButton(
                tr(
                    "Volver a mi ubicación",
                    "Back to my location",
                    "Revenir à ma position",
                    "Zurück zu meinem Standort",
                    "Torna alla mia posizione",
                    "現在地に戻る",
                ),
                { onPick(null) },
                Modifier.fillMaxWidth(),
                ButtonStyle.Soft,
                icon = Icons.Rounded.MyLocation,
                compact = true,
            )
        }
        if (searching) {
            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp))
            }
        } else if (text.trim().length >= 2 && results.isEmpty()) {
            Text(
                tr(
                    "No encuentro ese lugar. Prueba con otro nombre.",
                    "I can't find that place. Try another name.",
                    "Je ne trouve pas ce lieu. Essaie un autre nom.",
                    "Diesen Ort finde ich nicht. Versuche einen anderen Namen.",
                    "Non trovo questo luogo. Prova con un altro nome.",
                    "その場所が見つかりません。別の名前で試してください。",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        results.forEach { place ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .clickable { onPick(place) }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LocationCity, contentDescription = null, tint = Blue, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(place.name, style = MaterialTheme.typography.titleMedium)
                    if (place.subtitle.isNotBlank()) {
                        Text(place.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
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
private fun ForecastContent(state: ForecastState.Ready, onPickPlace: () -> Unit) {
    val data = state.data
    val today = data.days.firstOrNull()
    Column(
        Modifier
            .heightIn(max = 560.dp)
            .scrollWithBar(),
    ) {
        Hero(state.city, data, state.located, state.chosen, state.zone, onPickPlace)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            today?.let { WeatherForecastParserAdvice(it, data) }

            SectionTitle(tr("Próximas horas", "Next hours", "Prochaines heures", "Nächste Stunden", "Prossime ore", "この先の時間"))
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
                SectionTitle(tr("Hoy en detalle", "Today in detail", "Aujourd’hui en détail", "Heute im Detail", "Oggi nel dettaglio", "今日の詳細"))
                Details(today, data)
            }

            SectionTitle(tr("Próximos días", "Next days", "Jours suivants", "Nächste Tage", "Prossimi giorni", "この先の日"))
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
                    "データ：${data.source}。",
                )) + tr(
                    "Previsión orientativa.",
                    "Approximate forecast.",
                    "Prévisions approximatives.",
                    "Ungefähre Vorhersage.",
                    "Previsioni approssimative.",
                    "予報は目安です。",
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
private fun Hero(city: String, data: WeekForecast, located: Boolean, chosen: Boolean, zone: java.time.ZoneId?, onPickPlace: () -> Unit) {
    val cur = data.current
    val kind = skyKindFor(cur.code)
    val night = !cur.isDay
    val scene = sceneColors(kind, night)
    val ink = if (scene.dark) Color.White else Color(0xFF1B2440)
    val today = data.days.firstOrNull()
    Box(Modifier.fillMaxWidth()) {
        WeatherScene(kind, night, LocalDate.now().monthValue in 9..11, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // El lugar se puede tocar para consultar el tiempo de otro sitio; la flecha indica que abre un buscador.
            val pickLabel = tr(
                "Cambiar el lugar",
                "Change place",
                "Changer de lieu",
                "Ort ändern",
                "Cambia luogo",
                "場所を変更",
            )
            Row(
                Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(50))
                    .background(ink.copy(alpha = 0.14f))
                    .clickable(onClickLabel = pickLabel, onClick = onPickPlace)
                    .heightIn(min = 44.dp)
                    .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (located || chosen) {
                    Icon(
                        if (chosen) Icons.Rounded.Place else Icons.Rounded.MyLocation,
                        contentDescription = if (chosen) null else tr(
                            "Tu ubicación",
                            "Your location",
                            "Ta position",
                            "Dein Standort",
                            "La tua posizione",
                            "現在地",
                        ),
                        tint = ink.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    city,
                    style = MaterialTheme.typography.titleMedium,
                    color = ink.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = pickLabel, tint = ink.copy(alpha = 0.9f), modifier = Modifier.size(24.dp))
            }
            // Hora de allí (si no es la del móvil) y altitud del punto si es de montaña: explican horas y temperaturas.
            val notes = listOfNotNull(
                zone?.let {
                    val time = java.time.LocalTime.now(it).let { t -> "%02d:%02d".format(t.hour, t.minute) }
                    tr(
                        "Hora local $time",
                        "Local time $time",
                        "Heure locale $time",
                        "Ortszeit $time",
                        "Ora locale $time",
                        "現地時刻 $time",
                    )
                },
                data.altitudeM?.takeIf { it >= MOUNTAIN_METERS }?.let {
                    val meters = String.format(es, "%,d", it)
                    tr(
                        "Altitud $meters m",
                        "Elevation $meters m",
                        "Altitude $meters m",
                        "Höhe $meters m",
                        "Altitudine $meters m",
                        "標高 $meters m",
                    )
                },
            )
            if (notes.isNotEmpty()) {
                Text(
                    notes.joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = ink.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.End),
                )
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
                            "最高 ${it.maxC}° · 最低 ${it.minC}°",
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
        Triple(Icons.Rounded.Thermostat, tr("Sensación", "Feels like", "Ressenti", "Gefühlt", "Percepita", "体感温度"), "${cur.feelsC}°"),
        Triple(Icons.Rounded.WaterDrop, tr("Humedad", "Humidity", "Humidité", "Luftfeuchtigkeit", "Umidità", "湿度"), "${cur.humidity}%"),
        Triple(Icons.Rounded.Air, tr("Viento", "Wind", "Vent", "Wind", "Vento", "風"), "${cur.windKmh} km/h"),
        Triple(Icons.Rounded.WbSunny, tr("Índice UV", "UV index", "Indice UV", "UV-Index", "Indice UV", "UV 指数"), "${today.uv}"),
        Triple(Icons.Rounded.WbTwilight, tr(
            "Amanece",
            "Sunrise",
            "Lever du soleil",
            "Sonnenaufgang",
            "Alba",
            "日の出",
        ), today.sunrise?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "—"),
        Triple(Icons.Rounded.NightsStay, tr(
            "Anochece",
            "Sunset",
            "Coucher du soleil",
            "Sonnenuntergang",
            "Tramonto",
            "日の入り",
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
                    "今日の予想降水量：${"%.1f".format(es, today.rainMm)} mm",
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
        0 -> tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日")
        1 -> tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani", "明日")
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
