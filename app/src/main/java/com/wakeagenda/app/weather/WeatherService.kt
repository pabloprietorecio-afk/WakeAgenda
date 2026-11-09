package com.wakeagenda.app.weather

import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class WeatherForecast(
    val summary: String,
    val advice: String?,
    /** Código WMO del tiempo a la hora pedida (para elegir el icono). */
    val code: Int = 0,
    /** Temperatura prevista a esa hora, en °C; null si no hay dato horario. */
    val tempC: Int? = null,
)

/** Condiciones de ahora mismo (para el cielo animado). */
data class CurrentWeather(val code: Int, val tempC: Int, val isDay: Boolean, val windKmh: Double)

sealed interface WeatherResult {
    data class Success(val forecast: WeatherForecast) : WeatherResult
    data class LocationNotFound(val query: String) : WeatherResult
    data object OutOfRange : WeatherResult
    data object NetworkError : WeatherResult
}

/**
 * Previsión del tiempo con varias fuentes gratuitas: MET Norway como principal (unos 9 días, sin clave) y
 * WeatherAPI.com como respaldo (3 días, solo si hay clave). Todo sale de una misma previsión en bruto
 * ([ForecastData]), con una pequeña caché en memoria para no repetir peticiones.
 */
@Singleton
class WeatherService @Inject constructor(
    private val places: PlaceService,
    private val addresses: AddressSearchService,
) {
    private val cache = HashMap<String, Pair<Long, ForecastData>>()

    /**
     * Previsión en bruto de unas coordenadas: la principal y, si falla, el respaldo. null si ninguna responde.
     * Las horas van en [zone]: la del móvil, o la del lugar al consultar el tiempo de otro sitio.
     */
    suspend fun load(lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault()): ForecastData? = withContext(Dispatchers.IO) {
        val key = String.format(java.util.Locale.US, "%.2f,%.2f,%s", lat, lon, zone.id)
        val nowMs = System.currentTimeMillis()
        synchronized(cache) { cache[key] }?.let { (at, data) -> if (nowMs - at < CACHE_MILLIS) return@withContext data }
        val data = MetNorway.fetch(lat, lon, zone) ?: WeatherApiCom.fetch(lat, lon, zone)
        if (data != null) synchronized(cache) { cache[key] = nowMs to data }
        data
    }

    suspend fun forecastFor(
        location: String,
        date: LocalDate,
        place: Place? = null,
        time: LocalTime = LocalTime.NOON,
    ): WeatherResult = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        if (date.isBefore(today) || date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            return@withContext WeatherResult.OutOfRange
        }
        try {
            val lat: Double
            val lon: Double
            if (place != null) {
                lat = place.latitude
                lon = place.longitude
            } else {
                // Dirección completa escrita a mano («Calle Mayor, 5, Madrid»): se busca entera; si no aparece,
                // se prueba solo con la población (lo de antes de la primera coma). Un texto suelto sin números ni
                // comas («Casa», «Oficina») no se geocodifica entero: podría dar un sitio homónimo en otro país.
                val looksLikeAddress = location.any { it.isDigit() } || location.contains(',')
                val exact = if (looksLikeAddress) addresses.geocode(location) else null
                val found = exact?.let { it.latitude to it.longitude }
                    ?: places.search(location.substringBefore(",").trim()).firstOrNull()?.let { it.latitude to it.longitude }
                    ?: return@withContext WeatherResult.LocationNotFound(location)
                lat = found.first
                lon = found.second
            }
            val data = load(lat, lon) ?: return@withContext WeatherResult.NetworkError
            val day = data.day(date) ?: return@withContext WeatherResult.OutOfRange
            val sample = data.at(LocalDateTime.of(date, time))
            val base = buildForecast(day.code, day.maxC.toDouble(), day.minC.toDouble(), day.rainPct)
            WeatherResult.Success(
                base.copy(
                    code = sample?.code ?: day.code,
                    tempC = (sample?.tempC ?: ((day.maxC + day.minC) / 2.0)).roundToInt(),
                ),
            )
        } catch (e: Exception) {
            WeatherResult.NetworkError
        }
    }

    /** Tiempo actual en unas coordenadas; null si no hay red o la consulta falla. */
    suspend fun currentConditions(lat: Double, lon: Double): CurrentWeather? {
        val now = load(lat, lon)?.now ?: return null
        return CurrentWeather(now.code, now.tempC.roundToInt(), now.isDay, now.windKmh)
    }

    /** Hoy y los días siguientes (hasta 6), con detalle horario y valores de ahora; null si falla la consulta. */
    suspend fun weekForecast(lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault()): WeekForecast? =
        load(lat, lon, zone)?.toWeekForecast(LocalDateTime.now(zone))

    internal fun buildForecast(code: Int, tMax: Double, tMin: Double, rainProbability: Int): WeatherForecast {
        val max = tMax.roundToInt()
        val min = tMin.roundToInt()
        val summary = tr(
            "${skyDescription(code)} · máx $max° / mín $min° · lluvia $rainProbability%",
            "${skyDescription(code)} · max $max° / min $min° · rain $rainProbability%",
            "${skyDescription(code)} · max $max° / min $min° · pluie $rainProbability\u00A0%",
            "${skyDescription(code)} · max. $max° / min. $min° · Regen $rainProbability\u00A0%",
            "${skyDescription(code)} · max $max° / min $min° · pioggia $rainProbability%",
            "${skyDescription(code)} · 最高 ${max}° / 最低 ${min}° · 降水確率 ${rainProbability}%",
        )
        val advice = when {
            code in THUNDER_CODES -> tr(
                "Se prevén tormentas. Considera cambiar de plan o buscar un lugar cubierto.",
                "Thunderstorms are expected. Consider changing plans or finding a covered place.",
                "Des orages sont prévus. Pense à changer tes plans ou à trouver un endroit couvert.",
                "Gewitter sind angesagt. Überlege, deine Pläne zu ändern oder einen überdachten Ort zu finden.",
                "Sono previsti temporali. Valuta di cambiare programmi o di cercare un luogo coperto.",
                "雷雨が予想されます。予定を変更するか、屋根のある場所を探しましょう。",
            )
            code in SNOW_CODES -> tr(
                "Se prevé nieve. Abrígate y revisa el estado de los desplazamientos.",
                "Snow is expected. Dress warmly and check travel conditions.",
                "De la neige est prévue. Habille-toi chaudement et vérifie les conditions de circulation.",
                "Es ist Schnee angesagt. Zieh dich warm an und prüfe die Straßenverhältnisse.",
                "È prevista neve. Vestiti bene e controlla le condizioni di viaggio.",
                "雪が予想されます。暖かい服装で、交通状況を確認しましょう。",
            )
            rainProbability >= 60 -> tr(
                "Posibilidad de lluvia del $rainProbability%. Considera una ubicación cubierta.",
                "$rainProbability% chance of rain. Consider a covered location.",
                "$rainProbability\u00A0% de risque de pluie. Pense à un lieu couvert.",
                "$rainProbability\u00A0% Regenwahrscheinlichkeit. Denk an einen überdachten Ort.",
                "$rainProbability% di probabilità di pioggia. Valuta un luogo coperto.",
                "降水確率 ${rainProbability}%。屋根のある場所を検討しましょう。",
            )
            max >= 32 -> tr(
                "Se esperan $max°C. Recuerda llevar agua y protección solar.",
                "Expect $max°C. Remember to bring water and sun protection.",
                "Attends-toi à $max°C. Pense à emporter de l’eau et une protection solaire.",
                "Es wird bis zu $max°C warm. Denk an Wasser und Sonnenschutz.",
                "Aspettati $max°C. Ricordati di portare acqua e protezione solare.",
                "最高 ${max}°C の予想です。水と日焼け対策を忘れずに。",
            )
            min <= 2 -> tr(
                "Se esperan mínimas de $min°C. Abrígate bien.",
                "Lows of $min°C expected. Dress warmly.",
                "Minimales de $min°C prévues. Habille-toi chaudement.",
                "Tiefstwerte von $min°C erwartet. Zieh dich warm an.",
                "Minime di $min°C previste. Vestiti bene.",
                "最低 ${min}°C の予想です。暖かくしてください。",
            )
            else -> null
        }
        return WeatherForecast(summary, advice, code = code)
    }

    private fun skyDescription(code: Int): String = when (code) {
        0 -> tr("Despejado", "Clear", "Dégagé", "Klar", "Sereno", "晴れ")
        1, 2 -> tr("Poco nuboso", "Partly cloudy", "Peu nuageux", "Teils bewölkt", "Poco nuvoloso", "晴れ時々くもり")
        3 -> tr("Nublado", "Cloudy", "Nuageux", "Bewölkt", "Nuvoloso", "くもり")
        45, 48 -> tr("Niebla", "Fog", "Brouillard", "Nebel", "Nebbia", "霧")
        in 51..57 -> tr("Llovizna", "Drizzle", "Bruine", "Nieselregen", "Pioggerella", "霧雨")
        in 61..67 -> tr("Lluvia", "Rain", "Pluie", "Regen", "Pioggia", "降水")
        in SNOW_CODES -> tr("Nieve", "Snow", "Neige", "Schnee", "Neve", "雪")
        in 80..82 -> tr("Chubascos", "Showers", "Averses", "Schauer", "Rovesci", "にわか雨")
        in THUNDER_CODES -> tr("Tormenta", "Thunderstorm", "Orage", "Gewitter", "Temporale", "雷雨")
        else -> tr("Variable", "Changeable", "Variable", "Wechselhaft", "Variabile", "変わりやすい天気")
    }

    private companion object {
        /** MET Norway da unos 9 días de previsión. */
        const val MAX_DAYS_AHEAD = 8L
        const val CACHE_MILLIS = 15 * 60_000L
        val SNOW_CODES = setOf(71, 73, 75, 77, 85, 86)
        val THUNDER_CODES = setOf(95, 96, 99)
    }
}
