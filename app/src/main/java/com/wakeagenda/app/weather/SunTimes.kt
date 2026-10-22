package com.wakeagenda.app.weather

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Salida y puesta del sol calculadas (algoritmo astronómico estándar, precisión de unos minutos).
 * MET Norway no da estas horas en su previsión, así que se calculan aquí.
 */
object SunTimes {

    /** (salida, puesta) en hora local de [zone]; un valor es null si ese día el sol no sale o no se pone. */
    fun calculate(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): Pair<LocalTime?, LocalTime?> =
        event(date, lat, lon, zone, rising = true) to event(date, lat, lon, zone, rising = false)

    private fun rad(deg: Double) = Math.toRadians(deg)
    private fun deg(rad: Double) = Math.toDegrees(rad)
    private fun norm(value: Double, range: Double): Double {
        val r = value % range
        return if (r < 0) r + range else r
    }

    private fun event(date: LocalDate, lat: Double, lon: Double, zone: ZoneId, rising: Boolean): LocalTime? {
        val lngHour = lon / 15.0
        val t = date.dayOfYear + ((if (rising) 6.0 else 18.0) - lngHour) / 24.0
        val meanAnomaly = 0.9856 * t - 3.289
        val trueLongitude = norm(
            meanAnomaly + 1.916 * sin(rad(meanAnomaly)) + 0.020 * sin(rad(2 * meanAnomaly)) + 282.634,
            360.0,
        )
        var rightAscension = norm(deg(atan(0.91764 * tan(rad(trueLongitude)))), 360.0)
        rightAscension += floor(trueLongitude / 90.0) * 90.0 - floor(rightAscension / 90.0) * 90.0
        rightAscension /= 15.0

        val sinDec = 0.39782 * sin(rad(trueLongitude))
        val cosDec = cos(asin(sinDec))
        val cosHour = (cos(rad(90.833)) - sinDec * sin(rad(lat))) / (cosDec * cos(rad(lat)))
        if (cosHour > 1.0 || cosHour < -1.0) return null

        val hour = (if (rising) 360.0 - deg(acos(cosHour)) else deg(acos(cosHour))) / 15.0
        val localMeanTime = hour + rightAscension - 0.06571 * t - 6.622
        val utHours = norm(localMeanTime - lngHour, 24.0)
        val instant = date.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds((utHours * 3600).toLong())
        return instant.atZone(zone).toLocalTime().withNano(0)
    }
}
