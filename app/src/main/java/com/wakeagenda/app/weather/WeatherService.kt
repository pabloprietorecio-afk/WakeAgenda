package com.wakeagenda.app.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class WeatherForecast(
    val summary: String,
    val advice: String?,
)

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

    suspend fun forecastFor(location: String, date: LocalDate): WeatherResult = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        if (date.isBefore(today) || date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            return@withContext WeatherResult.OutOfRange
        }
        try {
            val geo = getJson(
                "https://geocoding-api.open-meteo.com/v1/search?name=${enc(location)}&count=1&language=es&format=json",
            )
            val place = geo.optJSONArray("results")?.optJSONObject(0)
                ?: return@withContext WeatherResult.LocationNotFound(location)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")

            val forecast = getJson(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&timezone=auto&start_date=$date&end_date=$date",
            )
            val daily = forecast.getJSONObject("daily")
            val code = daily.getJSONArray("weather_code").getInt(0)
            val tMax = daily.getJSONArray("temperature_2m_max").getDouble(0)
            val tMin = daily.getJSONArray("temperature_2m_min").getDouble(0)
            val rain = if (daily.getJSONArray("precipitation_probability_max").isNull(0)) 0
            else daily.getJSONArray("precipitation_probability_max").getInt(0)

            WeatherResult.Success(buildForecast(code, tMax, tMin, rain))
        } catch (e: Exception) {
            WeatherResult.NetworkError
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
        return WeatherForecast(summary, advice)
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

    private fun getJson(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        try {
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val MAX_DAYS_AHEAD = 15L
        val SNOW_CODES = setOf(71, 73, 75, 77, 85, 86)
        val THUNDER_CODES = setOf(95, 96, 99)
    }
}
