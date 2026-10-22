package com.wakeagenda.app.weather

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

/** Condiciones de ahora, con los detalles que se muestran en la ventana del tiempo. */
data class CurrentDetail(
    val code: Int,
    val tempC: Int,
    val feelsC: Int,
    val humidity: Int,
    val windKmh: Int,
    val isDay: Boolean,
)

data class HourPoint(val time: LocalDateTime, val tempC: Int, val code: Int, val rainPct: Int, val isDay: Boolean)

data class DayForecast(
    val date: LocalDate,
    val code: Int,
    val maxC: Int,
    val minC: Int,
    val rainPct: Int,
    val rainMm: Double,
    val windKmh: Int,
    val uv: Int,
    val sunrise: LocalTime?,
    val sunset: LocalTime?,
)

/** Hoy y los 5 días siguientes de una ciudad. [hours] son las próximas horas a partir de ahora. */
data class WeekForecast(val current: CurrentDetail, val hours: List<HourPoint>, val days: List<DayForecast>)

/** Convierte la respuesta de Open-Meteo (current + hourly + daily, timezone=auto) en [WeekForecast]. */
object WeekForecastParser {

    fun parse(json: JSONObject, hourStep: Int = 2, hourCount: Int = 12): WeekForecast {
        val cur = json.getJSONObject("current")
        val current = CurrentDetail(
            code = cur.getInt("weather_code"),
            tempC = cur.getDouble("temperature_2m").roundToInt(),
            feelsC = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")).roundToInt(),
            humidity = cur.optInt("relative_humidity_2m", 0),
            windKmh = cur.optDouble("wind_speed_10m", 0.0).roundToInt(),
            isDay = cur.optInt("is_day", 1) == 1,
        )
        val now = LocalDateTime.parse(cur.getString("time"))

        val h = json.getJSONObject("hourly")
        val times = h.getJSONArray("time")
        val temps = h.getJSONArray("temperature_2m")
        val codes = h.getJSONArray("weather_code")
        val rain = h.optJSONArray("precipitation_probability")
        val isDay = h.optJSONArray("is_day")
        val all = (0 until times.length()).mapNotNull { i ->
            if (temps.isNull(i) || codes.isNull(i)) return@mapNotNull null
            HourPoint(
                time = LocalDateTime.parse(times.getString(i)),
                tempC = temps.getDouble(i).roundToInt(),
                code = codes.getInt(i),
                rainPct = rain.intAt(i),
                isDay = isDay?.let { if (it.isNull(i)) true else it.getInt(i) == 1 } ?: true,
            )
        }
        val upcoming = all.filter { !it.time.isBefore(now.withMinute(0).withSecond(0).withNano(0)) }
        val hours = upcoming.filterIndexed { index, _ -> index % hourStep == 0 }.take(hourCount)

        val d = json.getJSONObject("daily")
        val dates = d.getJSONArray("time")
        val days = (0 until dates.length()).map { i ->
            DayForecast(
                date = LocalDate.parse(dates.getString(i)),
                code = d.getJSONArray("weather_code").getInt(i),
                maxC = d.getJSONArray("temperature_2m_max").getDouble(i).roundToInt(),
                minC = d.getJSONArray("temperature_2m_min").getDouble(i).roundToInt(),
                rainPct = d.optJSONArray("precipitation_probability_max").intAt(i),
                rainMm = d.optJSONArray("precipitation_sum")?.let { if (it.isNull(i)) 0.0 else it.getDouble(i) } ?: 0.0,
                windKmh = d.optJSONArray("wind_speed_10m_max")?.let { if (it.isNull(i)) 0 else it.getDouble(i).roundToInt() } ?: 0,
                uv = d.optJSONArray("uv_index_max")?.let { if (it.isNull(i)) 0 else it.getDouble(i).roundToInt() } ?: 0,
                sunrise = d.optJSONArray("sunrise")?.timeAt(i),
                sunset = d.optJSONArray("sunset")?.timeAt(i),
            )
        }
        return WeekForecast(current, hours, days)
    }

    private fun JSONArray?.intAt(i: Int): Int = if (this == null || isNull(i)) 0 else getInt(i)

    private fun JSONArray.timeAt(i: Int): LocalTime? =
        if (isNull(i)) null else runCatching { LocalDateTime.parse(getString(i)).toLocalTime() }.getOrNull()

    /** Consejo corto para hoy a partir de la previsión; null si no hay nada que destacar. */
    fun adviceFor(today: DayForecast, current: CurrentDetail): String? = when {
        today.code in setOf(95, 96, 99) -> "Hay riesgo de tormenta: mejor planes bajo techo."
        today.code in setOf(71, 73, 75, 77, 85, 86) -> "Se espera nieve: abrígate y ten cuidado al desplazarte."
        today.rainPct >= 60 -> "Lleva paraguas: la probabilidad de lluvia es del ${today.rainPct}%."
        today.maxC >= 32 -> "Día de mucho calor: hidrátate y evita las horas centrales."
        today.uv >= 7 -> "Índice UV alto (${today.uv}): usa protección solar."
        today.minC <= 2 -> "Mañana helada: abrígate bien al salir."
        today.windKmh >= 45 -> "Viento fuerte (${today.windKmh} km/h): cuidado en la calle."
        today.rainPct in 30..59 -> "Podría chispear (${today.rainPct}%): un paraguas pequeño no estorba."
        else -> null
    }
}
