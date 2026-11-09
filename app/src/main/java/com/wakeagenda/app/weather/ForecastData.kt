package com.wakeagenda.app.weather

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/** Una hora de previsión (o un tramo de [stepHours] horas si el proveedor solo da datos cada 6 h). Hora local del móvil. */
data class HourSample(
    val time: LocalDateTime,
    val tempC: Double,
    /** Código WMO (0 despejado … 95 tormenta), el que entiende el resto de la app. */
    val code: Int,
    val rainPct: Int,
    val rainMm: Double,
    val windKmh: Double,
    val humidity: Int,
    val uv: Double,
    val isDay: Boolean,
    val stepHours: Int = 1,
)

data class NowSample(
    val code: Int,
    val tempC: Double,
    val feelsC: Double,
    val humidity: Int,
    val windKmh: Double,
    val isDay: Boolean,
)

/**
 * Previsión en bruto de un proveedor, ya con el mismo formato sea cual sea su origen.
 * De aquí salen tanto el tiempo de ahora como la previsión semanal y la de un evento.
 */
data class ForecastData(
    val now: NowSample,
    val hours: List<HourSample>,
    /** Nombre del proveedor, para mostrar la fuente. */
    val source: String,
    val lat: Double,
    val lon: Double,
    val zone: ZoneId,
    /** Altitud en metros del punto de la previsión (la da MET Norway); null si el proveedor no la da. */
    val altitudeM: Int? = null,
) {
    val dates: List<LocalDate> get() = hours.map { it.time.toLocalDate() }.distinct().sorted()

    /** Resumen de un día; null si no hay datos de esa fecha. */
    fun day(date: LocalDate): DayForecast? {
        val list = hours.filter { it.time.toLocalDate() == date }
        if (list.isEmpty()) return null
        val daytime = list.filter { it.isDay }.ifEmpty { list }
        val code = daytime.maxByOrNull { severity(it.code) }?.code ?: list.first().code
        val (sunrise, sunset) = SunTimes.calculate(date, lat, lon, zone)
        return DayForecast(
            date = date,
            code = code,
            maxC = list.maxOf { it.tempC }.roundToInt(),
            minC = list.minOf { it.tempC }.roundToInt(),
            rainPct = list.maxOf { it.rainPct },
            rainMm = list.sumOf { it.rainMm },
            windKmh = list.maxOf { it.windKmh }.roundToInt(),
            uv = list.maxOf { it.uv }.roundToInt(),
            sunrise = sunrise,
            sunset = sunset,
        )
    }

    /** Dato que cubre el instante [at] (el último que empieza antes); null si no hay datos de ese día. */
    fun at(at: LocalDateTime): HourSample? =
        hours.filter { it.time.toLocalDate() == at.toLocalDate() && !it.time.isAfter(at) }.maxByOrNull { it.time }
            ?: hours.filter { it.time.toLocalDate() == at.toLocalDate() }.minByOrNull { it.time }

    /** Hoy y los días siguientes (hasta [dayCount]) más las próximas horas; null si no hay ningún día. */
    fun toWeekForecast(now: LocalDateTime, dayCount: Int = 6, hourStep: Int = 2, hourCount: Int = 12): WeekForecast? {
        val from = now.withMinute(0).withSecond(0).withNano(0)
        val upcoming = hours.filter { it.stepHours == 1 && !it.time.isBefore(from) }
        val picked = upcoming.filterIndexed { index, _ -> index % hourStep == 0 }.take(hourCount)
        val days = dates.filter { !it.isBefore(now.toLocalDate()) }.take(dayCount).mapNotNull { day(it) }
        if (days.isEmpty()) return null
        val n = this.now
        return WeekForecast(
            current = CurrentDetail(
                code = n.code,
                tempC = n.tempC.roundToInt(),
                feelsC = n.feelsC.roundToInt(),
                humidity = n.humidity,
                windKmh = n.windKmh.roundToInt(),
                isDay = n.isDay,
            ),
            hours = picked.map { HourPoint(it.time, it.tempC.roundToInt(), it.code, it.rainPct, it.isDay) },
            days = days,
            source = source,
            altitudeM = altitudeM,
        )
    }

    private fun severity(code: Int): Int = when (code) {
        in 95..99 -> 6
        in 71..77, 85, 86 -> 5
        in 51..67, in 80..82 -> 4
        45, 48 -> 3
        3 -> 2
        1, 2 -> 1
        else -> 0
    }
}

/** Sensación térmica aproximada: frío con viento (índice de enfriamiento) o calor con humedad. */
internal fun feelsLike(tempC: Double, humidity: Int, windKmh: Double): Double {
    if (tempC <= 10.0 && windKmh > 4.8) {
        val v = Math.pow(windKmh, 0.16)
        return 13.12 + 0.6215 * tempC - 11.37 * v + 0.3965 * tempC * v
    }
    if (tempC >= 27.0 && humidity >= 40) {
        val f = tempC * 9.0 / 5.0 + 32.0
        val r = humidity.toDouble()
        val hi = -42.379 + 2.04901523 * f + 10.14333127 * r - 0.22475541 * f * r - 0.00683783 * f * f -
            0.05481717 * r * r + 0.00122874 * f * f * r + 0.00085282 * f * r * r - 0.00000199 * f * f * r * r
        return (hi - 32.0) * 5.0 / 9.0
    }
    return tempC
}

/** Hora local en que el sol sale/se pone ese día; sirve para saber si una hora es de día. */
internal fun isDaylight(time: LocalDateTime, lat: Double, lon: Double, zone: ZoneId, cache: MutableMap<LocalDate, Pair<LocalTime?, LocalTime?>>): Boolean {
    val (rise, set) = cache.getOrPut(time.toLocalDate()) { SunTimes.calculate(time.toLocalDate(), lat, lon, zone) }
    if (rise == null || set == null) return true
    val t = time.toLocalTime()
    return !t.isBefore(rise) && t.isBefore(set)
}
