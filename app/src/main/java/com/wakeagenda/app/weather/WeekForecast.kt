package com.wakeagenda.app.weather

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
