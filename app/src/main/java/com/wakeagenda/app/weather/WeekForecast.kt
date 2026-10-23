package com.wakeagenda.app.weather

import com.wakeagenda.app.i18n.tr
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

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

/** Hoy y los días siguientes de una ciudad. [hours] son las próximas horas a partir de ahora; [source] el proveedor. */
data class WeekForecast(
    val current: CurrentDetail,
    val hours: List<HourPoint>,
    val days: List<DayForecast>,
    val source: String = "",
)

object WeekForecastParser {

    /** Consejo corto para hoy a partir de la previsión; null si no hay nada que destacar. */
    fun adviceFor(today: DayForecast, current: CurrentDetail): String? = when {
        today.code in setOf(95, 96, 99) -> tr("Hay riesgo de tormenta: mejor planes bajo techo.", "There is a risk of thunderstorms: better to plan indoors.")
        today.code in setOf(71, 73, 75, 77, 85, 86) -> tr("Se espera nieve: abrígate y ten cuidado al desplazarte.", "Snow is expected: dress warmly and take care when travelling.")
        today.rainPct >= 60 -> tr("Lleva paraguas: la probabilidad de lluvia es del ${today.rainPct}%.", "Take an umbrella: the chance of rain is ${today.rainPct}%.")
        today.maxC >= 32 -> tr("Día de mucho calor: hidrátate y evita las horas centrales.", "Very hot day: stay hydrated and avoid the middle of the day.")
        today.uv >= 7 -> tr("Índice UV alto (${today.uv}): usa protección solar.", "High UV index (${today.uv}): use sun protection.")
        today.minC <= 2 -> tr("Mañana helada: abrígate bien al salir.", "Frosty morning: dress warmly when you head out.")
        today.windKmh >= 45 -> tr("Viento fuerte (${today.windKmh} km/h): cuidado en la calle.", "Strong wind (${today.windKmh} km/h): take care outside.")
        today.rainPct in 30..59 -> tr("Podría chispear (${today.rainPct}%): un paraguas pequeño no estorba.", "It might drizzle (${today.rainPct}%): a small umbrella won't hurt.")
        else -> null
    }
}
