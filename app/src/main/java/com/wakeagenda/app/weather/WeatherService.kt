package com.wakeagenda.app.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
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
 * Previsión vía Open-Meteo (sin clave de API). Antes de publicar con anuncios o Premium hay que
 * revisar sus condiciones de uso comercial y, si procede, contratar su plan de pago o cambiar
 * de proveedor (OpenWeather, WeatherAPI...). El acceso está aislado tras esta clase.
 */
@Singleton
class WeatherService @Inject constructor() {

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
                val geo = getJson(
                    "https://geocoding-api.open-meteo.com/v1/search?name=${enc(location.substringBefore(",").trim())}&count=1&language=es&format=json",
                )
                val found = geo.optJSONArray("results")?.optJSONObject(0)
                    ?: return@withContext WeatherResult.LocationNotFound(location)
                lat = found.getDouble("latitude")
                lon = found.getDouble("longitude")
            }

            val forecast = getJson(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&hourly=weather_code,temperature_2m" +
                    "&timezone=auto&start_date=$date&end_date=$date",
            )
            val daily = forecast.getJSONObject("daily")
            val code = daily.getJSONArray("weather_code").getInt(0)
            val tMax = daily.getJSONArray("temperature_2m_max").getDouble(0)
            val tMin = daily.getJSONArray("temperature_2m_min").getDouble(0)
            val rain = if (daily.getJSONArray("precipitation_probability_max").isNull(0)) 0
            else daily.getJSONArray("precipitation_probability_max").getInt(0)

            // Dato horario para la hora exacta del evento; si falta, se usa el del día completo.
            val hourly = forecast.optJSONObject("hourly")
            val hourIndex = time.hour
            val hourCode = hourly?.optJSONArray("weather_code")
                ?.takeIf { !it.isNull(hourIndex) }?.getInt(hourIndex)
            val hourTemp = hourly?.optJSONArray("temperature_2m")
                ?.takeIf { !it.isNull(hourIndex) }?.getDouble(hourIndex)

            val base = buildForecast(code, tMax, tMin, rain)
            WeatherResult.Success(
                base.copy(
                    code = hourCode ?: code,
                    tempC = (hourTemp ?: ((tMax + tMin) / 2)).roundToInt(),
                ),
            )
        } catch (e: Exception) {
            WeatherResult.NetworkError
        }
    }

    /** Tiempo actual en unas coordenadas; null si no hay red o la consulta falla. */
    suspend fun currentConditions(lat: Double, lon: Double): CurrentWeather? = withContext(Dispatchers.IO) {
        try {
            val current = getJson(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=weather_code,temperature_2m,wind_speed_10m,is_day&timezone=auto",
            ).getJSONObject("current")
            CurrentWeather(
                code = current.getInt("weather_code"),
                tempC = current.getDouble("temperature_2m").roundToInt(),
                isDay = current.getInt("is_day") == 1,
                windKmh = current.getDouble("wind_speed_10m"),
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Hoy y los 5 días siguientes, con detalle horario y valores de ahora; null si falla la consulta. */
    suspend fun weekForecast(lat: Double, lon: Double): WeekForecast? = withContext(Dispatchers.IO) {
        try {
            WeekForecastParser.parse(
                getJson(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day" +
                        "&hourly=temperature_2m,weather_code,precipitation_probability,is_day" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max," +
                        "precipitation_sum,wind_speed_10m_max,uv_index_max,sunrise,sunset" +
                        "&timezone=auto&forecast_days=6",
                ),
            )
        } catch (e: Exception) {
            null
        }
    }

    internal fun buildForecast(code: Int, tMax: Double, tMin: Double, rainProbability: Int): WeatherForecast {
        val max = tMax.roundToInt()
        val min = tMin.roundToInt()
        val summary = "${skyDescription(code)} · máx $max° / mín $min° · lluvia $rainProbability%"
        val advice = when {
            code in THUNDER_CODES -> "Se prevén tormentas. Considera cambiar de plan o buscar un lugar cubierto."
            code in SNOW_CODES -> "Se prevé nieve. Abrígate y revisa el estado de los desplazamientos."
            rainProbability >= 60 -> "Posibilidad de lluvia del $rainProbability%. Considera una ubicación cubierta."
            max >= 32 -> "Se esperan $max°C. Recuerda llevar agua y protección solar."
            min <= 2 -> "Se esperan mínimas de $min°C. Abrígate bien."
            else -> null
        }
        return WeatherForecast(summary, advice, code = code)
    }

    private fun skyDescription(code: Int): String = when (code) {
        0 -> "Despejado"
        1, 2 -> "Poco nuboso"
        3 -> "Nublado"
        45, 48 -> "Niebla"
        in 51..57 -> "Llovizna"
        in 61..67 -> "Lluvia"
        in SNOW_CODES -> "Nieve"
        in 80..82 -> "Chubascos"
        in THUNDER_CODES -> "Tormenta"
        else -> "Variable"
    }

    private fun getJson(url: String): JSONObject = httpGetJson(url)

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val MAX_DAYS_AHEAD = 15L
        val SNOW_CODES = setOf(71, 73, 75, 77, 85, 86)
        val THUNDER_CODES = setOf(95, 96, 99)
    }
}
