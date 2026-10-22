package com.wakeagenda.app.weather

import com.wakeagenda.app.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Proveedor de respaldo: WeatherAPI.com (plan gratuito: 3 días, con clave y atribución obligatoria).
 * Sin clave configurada ([BuildConfig.WEATHERAPI_KEY] vacía) no se usa.
 */
object WeatherApiCom {
    const val SOURCE = "WeatherAPI.com"

    val enabled: Boolean get() = BuildConfig.WEATHERAPI_KEY.isNotBlank()

    fun fetch(lat: Double, lon: Double, zone: ZoneId): ForecastData? {
        if (!enabled) return null
        val q = URLEncoder.encode(String.format(Locale.US, "%.4f,%.4f", lat, lon), "UTF-8")
        val url = "https://api.weatherapi.com/v1/forecast.json?key=${URLEncoder.encode(BuildConfig.WEATHERAPI_KEY, "UTF-8")}" +
            "&q=$q&days=3&aqi=no&alerts=no&lang=es"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 12_000
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            WeatherApiParser.parse(connection.inputStream.bufferedReader().use { it.readText() }, zone, lat, lon)
        } catch (e: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}

object WeatherApiParser {
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun parse(text: String, zone: ZoneId, lat: Double, lon: Double): ForecastData? {
        val root = JSONObject(text)
        val tz = runCatching { ZoneId.of(root.getJSONObject("location").getString("tz_id")) }.getOrDefault(zone)
        val cur = root.getJSONObject("current")
        val temp = cur.getDouble("temp_c")
        val humidity = cur.optInt("humidity", 0)
        val wind = cur.optDouble("wind_kph", 0.0)
        val now = NowSample(
            code = conditionToWmo(cur.getJSONObject("condition").getInt("code")),
            tempC = temp,
            feelsC = cur.optDouble("feelslike_c", temp),
            humidity = humidity,
            windKmh = wind,
            isDay = cur.optInt("is_day", 1) == 1,
        )
        val hours = ArrayList<HourSample>()
        val days = root.getJSONObject("forecast").getJSONArray("forecastday")
        for (d in 0 until days.length()) {
            val list = days.getJSONObject(d).getJSONArray("hour")
            for (h in 0 until list.length()) {
                val o = list.getJSONObject(h)
                // La hora viene en la zona del lugar; se pasa a la del móvil.
                val local = LocalDateTime.parse(o.getString("time"), timeFormat).atZone(tz).withZoneSameInstant(zone).toLocalDateTime()
                hours += HourSample(
                    time = local,
                    tempC = o.getDouble("temp_c"),
                    code = conditionToWmo(o.getJSONObject("condition").getInt("code")),
                    rainPct = maxOf(o.optInt("chance_of_rain", 0), o.optInt("chance_of_snow", 0)),
                    rainMm = o.optDouble("precip_mm", 0.0),
                    windKmh = o.optDouble("wind_kph", 0.0),
                    humidity = o.optInt("humidity", 0),
                    uv = o.optDouble("uv", 0.0),
                    isDay = o.optInt("is_day", 1) == 1,
                )
            }
        }
        if (hours.isEmpty()) return null
        return ForecastData(now, hours, WeatherApiCom.SOURCE, lat, lon, zone)
    }

    /** Código de condición de WeatherAPI → código WMO que usa la app. */
    fun conditionToWmo(code: Int): Int = when (code) {
        1000 -> 0
        1003 -> 2
        1006, 1009 -> 3
        1030, 1135 -> 45
        1147 -> 48
        1063, 1150, 1153 -> 51
        1072, 1168 -> 56
        1171 -> 57
        1180, 1183 -> 61
        1186, 1189 -> 63
        1192, 1195 -> 65
        1198, 1069, 1204 -> 66
        1201, 1207 -> 67
        1066, 1210, 1213 -> 71
        1114, 1216, 1219 -> 73
        1117, 1222, 1225 -> 75
        1237 -> 77
        1240 -> 80
        1243 -> 81
        1246 -> 82
        1249, 1255, 1261 -> 85
        1252, 1258, 1264 -> 86
        1087, 1273, 1276, 1279, 1282 -> 95
        else -> 3
    }
}
