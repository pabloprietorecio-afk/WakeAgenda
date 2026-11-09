package com.wakeagenda.app.weather

import java.text.Normalizer
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Elección (pura y comprobable) de la población que representa a una zona que no es una población: una isla, una
 * provincia o una comarca. El Geocoder devuelve para «Tenerife» el centro de la isla, que cae en las laderas del Teide
 * a unos 2.500 m, y el tiempo de ese punto (3° y niebla) no es el de la isla; se usa en su lugar la población principal
 * cercana (la capital de la provincia si está a menos de [MAX_KM]).
 */
object AreaTowns {
    /** Distancia máxima entre el centro de la zona y la población elegida (Tenerife: unos 42 km hasta su capital). */
    const val MAX_KM = 60.0

    data class Candidate(val name: String, val lat: Double, val lon: Double)

    /**
     * Índice en [towns] de la población elegida para la zona con centro en ([lat], [lon]), buscada por el nombre
     * [searched] (su provincia o comunidad): primero la que se llama igual que lo buscado («Santa Cruz de Tenerife»),
     * si no la más cercana; solo entre las que están a menos de [MAX_KM]. null si no hay ninguna.
     */
    fun pick(lat: Double, lon: Double, searched: String, towns: List<Candidate>): Int? {
        val near = towns.withIndex().filter { distanceKm(lat, lon, it.value.lat, it.value.lon) <= MAX_KM }
        if (near.isEmpty()) return null
        near.firstOrNull { sameName(it.value.name, searched) }?.let { return it.index }
        return near.minByOrNull { distanceKm(lat, lon, it.value.lat, it.value.lon) }?.index
    }

    /** Mismo nombre sin tener en cuenta mayúsculas ni tildes («Santa Cruz de Tenerife» = «santa cruz de tenerife»). */
    fun sameName(a: String, b: String): Boolean = normalize(a) == normalize(b)

    /** ¿Parece un nombre de lugar y no un número de portal o un código postal? */
    fun isName(text: String?): Boolean = text != null && text.isNotBlank() && text.any { it.isLetter() }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Distancia en km entre dos puntos (fórmula del haversine). */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
