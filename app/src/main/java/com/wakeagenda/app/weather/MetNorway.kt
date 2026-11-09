package com.wakeagenda.app.weather

import com.wakeagenda.app.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Proveedor principal: MET Norway (locationforecast 2.0). Sin clave, datos CC BY 4.0 (hay que citarlo).
 * Reglas de uso: User-Agent propio con contacto, coordenadas con 4 decimales y no repetir peticiones
 * (la caché está en [WeatherService]).
 */
object MetNorway {
    const val SOURCE = "MET Norway"

    /** Descarga y convierte la previsión; null si no hay red o el servicio responde con error. */
    fun fetch(lat: Double, lon: Double, zone: ZoneId): ForecastData? {
        val url = "https://api.met.no/weatherapi/locationforecast/2.0/complete?" +
            "lat=${String.format(Locale.US, "%.4f", lat)}&lon=${String.format(Locale.US, "%.4f", lon)}"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} ${BuildConfig.MET_CONTACT}")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            MetNorwayParser.parse(connection.inputStream.bufferedReader().use { it.readText() }, zone, lat, lon)
        } catch (e: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}

/** Lectura (pura y comprobable) de la respuesta de MET Norway. */
object MetNorwayParser {

    fun parse(text: String, zone: ZoneId, lat: Double, lon: Double): ForecastData? {
        val root = JSONObject(text)
        val series = root.getJSONObject("properties").getJSONArray("timeseries")
        // geometry.coordinates = [lon, lat, altitud]: la altitud con la que MET calcula la temperatura de ese punto.
        val altitude = root.optJSONObject("geometry")?.optJSONArray("coordinates")
            ?.takeIf { it.length() >= 3 }?.optDouble(2, Double.NaN)?.takeIf { !it.isNaN() }?.roundToInt()
        val sunCache = HashMap<LocalDate, Pair<LocalTime?, LocalTime?>>()
        val hours = ArrayList<HourSample>()
        var now: NowSample? = null
        for (i in 0 until series.length()) {
            val entry = series.getJSONObject(i)
            val time = Instant.parse(entry.getString("time")).atZone(zone).toLocalDateTime()
            val data = entry.getJSONObject("data")
            val instant = data.getJSONObject("instant").getJSONObject("details")
            val next1 = data.optJSONObject("next_1_hours")
            val next6 = data.optJSONObject("next_6_hours")
            val next12 = data.optJSONObject("next_12_hours")
            // El último punto de la serie solo trae datos instantáneos, sin tramo siguiente.
            val period = next1 ?: next6 ?: continue
            val step = if (next1 != null) 1 else 6
            val details = period.optJSONObject("details")
            val code = symbolToWmo(period.optJSONObject("summary")?.optString("symbol_code").orEmpty())
            val temp = instant.optDouble("air_temperature", Double.NaN)
            if (temp.isNaN()) continue
            val humidity = instant.optDouble("relative_humidity", 0.0).toInt()
            val windKmh = instant.optDouble("wind_speed", 0.0) * 3.6
            val daylight = isDaylight(time, lat, lon, zone, sunCache)
            val rainPct = listOf(details, next6?.optJSONObject("details"), next12?.optJSONObject("details"))
                .firstNotNullOfOrNull { d -> d?.takeIf { it.has("probability_of_precipitation") }?.getDouble("probability_of_precipitation") }
                ?.toInt() ?: 0
            hours += HourSample(
                time = time,
                tempC = temp,
                code = code,
                rainPct = rainPct,
                rainMm = details?.optDouble("precipitation_amount", 0.0) ?: 0.0,
                windKmh = windKmh,
                humidity = humidity,
                uv = instant.optDouble("ultraviolet_index_clear_sky", 0.0),
                isDay = daylight,
                stepHours = step,
            )
            if (now == null) {
                now = NowSample(code, temp, feelsLike(temp, humidity, windKmh), humidity, windKmh, daylight)
            }
        }
        if (now == null || hours.isEmpty()) return null
        return ForecastData(now, hours, MetNorway.SOURCE, lat, lon, zone, altitude)
    }

    /** Símbolo de MET («lightrain_day», «partlycloudy_night»…) → código WMO que usa la app. */
    fun symbolToWmo(symbol: String): Int {
        val base = symbol.substringBefore("_")
        val heavy = base.startsWith("heavy")
        val light = base.startsWith("light")
        val showers = base.contains("showers")
        return when {
            base.contains("thunder") -> if (heavy) 99 else 95
            base.contains("snow") -> if (showers) (if (heavy) 86 else 85) else if (light) 71 else if (heavy) 75 else 73
            base.contains("sleet") -> if (light) 66 else 67
            base.contains("rain") -> when {
                showers -> if (light) 80 else if (heavy) 82 else 81
                light -> 61
                heavy -> 65
                else -> 63
            }
            base == "clearsky" -> 0
            base == "fair" -> 1
            base == "partlycloudy" -> 2
            base == "cloudy" -> 3
            base == "fog" -> 45
            else -> 3
        }
    }
}
