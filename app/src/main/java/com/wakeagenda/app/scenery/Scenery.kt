package com.wakeagenda.app.scenery

import com.wakeagenda.app.i18n.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Paisaje del fondo animado (cabecera de Inicio y franja de las demás pestañas). */
enum class Scenery {
    METROPOLIS, CITY, TOWN, MOUNTAIN, COUNTRYSIDE, COAST;

    val label: String
        get() = when (this) {
            METROPOLIS -> tr("Gran ciudad", "Big city", "Grande ville", "Großstadt", "Grande città", "大都市")
            CITY -> tr("Ciudad", "City", "Ville", "Stadt", "Città", "都市")
            TOWN -> tr("Pueblo", "Town", "Village", "Kleinstadt", "Paese", "町")
            MOUNTAIN -> tr("Montaña", "Mountains", "Montagne", "Berge", "Montagna", "山")
            COUNTRYSIDE -> tr("Campo", "Countryside", "Campagne", "Land", "Campagna", "田園")
            COAST -> tr("Costa", "Coast", "Côte", "Küste", "Costa", "海辺")
        }

    val isUrban: Boolean get() = this == METROPOLIS || this == CITY || this == TOWN
}

/** Lo que hay detrás: montañas, llanura con lomas suaves o el mar. */
enum class Terrain { FLAT, MOUNTAIN, COAST }

/** Escena completa: el paisaje y, detrás, el terreno (una ciudad junto al mar se ve con el mar al fondo). */
data class SceneSpec(val scenery: Scenery, val terrain: Terrain) {
    companion object {
        /** Sin ciudad elegida (o mientras se calcula): las montañas de siempre. */
        val DEFAULT = SceneSpec(Scenery.MOUNTAIN, Terrain.MOUNTAIN)

        /** Escena de un paisaje elegido a mano. En las urbanas se conserva el terreno detectado (p. ej. el mar). */
        fun manual(scenery: Scenery, detectedTerrain: Terrain?): SceneSpec = when (scenery) {
            Scenery.MOUNTAIN -> SceneSpec(scenery, Terrain.MOUNTAIN)
            Scenery.COUNTRYSIDE -> SceneSpec(scenery, Terrain.FLAT)
            Scenery.COAST -> SceneSpec(scenery, Terrain.COAST)
            else -> SceneSpec(scenery, detectedTerrain ?: Terrain.FLAT)
        }
    }
}

/**
 * Poblaciones de 10.000 habitantes o más (GeoNames), ordenadas por latitud. Coordenadas en diezmilésimas de grado.
 */
class PlaceIndex(
    private val latE4: IntArray,
    private val lonE4: IntArray,
    private val population: IntArray,
    private val capital: BooleanArray,
) {
    val size: Int get() = latE4.size

    /** Llama a [action] con cada población a menos de [km] (aprox.) del punto. */
    inline fun forEachNear(lat: Double, lon: Double, km: Double, action: (lat: Double, lon: Double, population: Int, capital: Boolean) -> Unit) {
        val dLat = km / 111.0
        val dLon = km / (111.0 * max(cos(Math.toRadians(lat)), 0.05))
        var i = lowerBound(((lat - dLat) * 1e4).toInt())
        val top = ((lat + dLat) * 1e4).toInt()
        while (i < size && latAt(i) <= top) {
            val plon = lonAt(i) / 1e4
            val dl = abs(plon - lon)
            if (min(dl, 360 - dl) <= dLon) action(latAt(i) / 1e4, plon, populationAt(i), capitalAt(i))
            i++
        }
    }

    fun latAt(i: Int) = latE4[i]
    fun lonAt(i: Int) = lonE4[i]
    fun populationAt(i: Int) = population[i]
    fun capitalAt(i: Int) = capital[i]

    fun lowerBound(latE4Min: Int): Int {
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (latE4[mid] < latE4Min) lo = mid + 1 else hi = mid
        }
        return lo
    }

    companion object {
        /** Lee places.bin (formato en tools/build_scenery_data.py). */
        fun parse(bytes: ByteArray): PlaceIndex {
            require(bytes.size >= 8 && String(bytes, 0, 4, Charsets.US_ASCII) == "WAP1") { "places.bin no válido" }
            val n = u32(bytes, 4)
            val lat = IntArray(n)
            val lon = IntArray(n)
            val pop = IntArray(n)
            val cap = BooleanArray(n)
            for (i in 0 until n) {
                val o = 8 + i * 8
                lat[i] = i24(bytes, o)
                lon[i] = i24(bytes, o + 3)
                val p = ((bytes[o + 6].toInt() and 0xFF) shl 8) or (bytes[o + 7].toInt() and 0xFF)
                pop[i] = (p and 0x7FFF) * 100
                cap[i] = p and 0x8000 != 0
            }
            return PlaceIndex(lat, lon, pop, cap)
        }
    }
}

/** Rejilla mundial del terreno (terrain.bin): mar, llano, montaña o costa en celdas de 1/16 de grado. */
class TerrainGrid private constructor(
    private val bytes: ByteArray,
    private val res: Int,
    private val latNorth: Int,
    private val width: Int,
    private val height: Int,
    private val rowOffsets: IntArray,
    private val base: Int,
) {
    /** Clase de la celda (0 mar, 1 llano, 2 montaña, 3 costa) o null fuera de la rejilla (zonas polares). */
    fun classAt(lat: Double, lon: Double): Int? {
        val row = floor((latNorth - lat) * res).toInt()
        if (row < 0 || row >= height) return null
        val col = Math.floorMod(floor((lon + 180.0) * res).toInt(), width)
        var pos = base + rowOffsets[row]
        var x = 0
        while (pos < bytes.size) {
            var v = 0
            var shift = 0
            while (true) {
                val b = bytes[pos++].toInt() and 0xFF
                v = v or ((b and 0x7F) shl shift)
                shift += 7
                if (b and 0x80 == 0) break
            }
            val run = v ushr 2
            if (col < x + run) return v and 3
            x += run
        }
        return null
    }

    /** Terreno del punto. Si la celda es de mar (el centro de un pueblo costero puede caer en una), es costa. */
    fun terrainAt(lat: Double, lon: Double): Terrain = when (classAt(lat, lon)) {
        SEA, COAST_CLASS -> Terrain.COAST
        MOUNTAIN_CLASS -> Terrain.MOUNTAIN
        else -> Terrain.FLAT
    }

    companion object {
        const val SEA = 0
        const val FLAT_CLASS = 1
        const val MOUNTAIN_CLASS = 2
        const val COAST_CLASS = 3

        fun parse(bytes: ByteArray): TerrainGrid {
            require(bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "WAT1") { "terrain.bin no válido" }
            val res = u16(bytes, 4)
            val latNorth = u16(bytes, 6).toShort().toInt()
            val width = u16(bytes, 8)
            val height = u16(bytes, 10)
            val offsets = IntArray(height) { u32(bytes, 12 + it * 4) }
            return TerrainGrid(bytes, res, latNorth, width, height, offsets, 12 + height * 4)
        }
    }
}

private fun u16(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

private fun u32(b: ByteArray, o: Int): Int =
    ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

private fun i24(b: ByteArray, o: Int): Int {
    val v = ((b[o].toInt() and 0xFF) shl 16) or ((b[o + 1].toInt() and 0xFF) shl 8) or (b[o + 2].toInt() and 0xFF)
    return if (v and 0x800000 != 0) v - 0x1000000 else v
}

/**
 * Decide el paisaje de una ubicación (las mismas reglas que tools/build_scenery_data.py, que comprueba unas cuantas
 * localidades conocidas al generar los datos):
 *
 * - Se busca la población «en la que estás»: la que tiene su centro más cerca en proporción a su tamaño (su núcleo
 *   urbano se estima con unos 5.000 habitantes por km², más 1 km de margen).
 * - 500.000 habitantes o más: gran ciudad. 100.000 o más, o capital con 30.000 o más: ciudad. Un pueblo grande a menos
 *   de 25 km de una gran ciudad es parte de su área metropolitana: ciudad. El resto (10.000 o más): pueblo.
 * - Si no estás en ninguna de 10.000 habitantes o más, manda el terreno: costa, montaña o campo.
 */
object SceneryClassifier {
    const val METROPOLIS_POPULATION = 500_000
    const val CITY_POPULATION = 100_000
    const val CAPITAL_CITY_POPULATION = 30_000
    const val METRO_RADIUS_KM = 25.0

    fun urbanRadiusKm(population: Int): Double = max(1.5, sqrt(population / 5000.0 / PI)) + 1.0

    fun classify(lat: Double, lon: Double, places: PlaceIndex, terrain: Terrain): SceneSpec {
        var bestScore = Double.MAX_VALUE
        var bestPopulation = 0
        var bestCapital = false
        var bigCityNear = false
        places.forEachNear(lat, lon, METRO_RADIUS_KM + 5) { plat, plon, pop, capital ->
            val d = distanceKm(lat, lon, plat, plon)
            if (pop >= METROPOLIS_POPULATION && d <= METRO_RADIUS_KM) bigCityNear = true
            val r = urbanRadiusKm(pop)
            if (d <= r && d / r < bestScore) {
                bestScore = d / r
                bestPopulation = pop
                bestCapital = capital
            }
        }
        val scenery = when {
            bestPopulation >= METROPOLIS_POPULATION -> Scenery.METROPOLIS
            bestPopulation > 0 && (bestPopulation >= CITY_POPULATION || (bestCapital && bestPopulation >= CAPITAL_CITY_POPULATION) || bigCityNear) -> Scenery.CITY
            bestPopulation > 0 -> Scenery.TOWN
            terrain == Terrain.COAST -> Scenery.COAST
            terrain == Terrain.MOUNTAIN -> Scenery.MOUNTAIN
            else -> Scenery.COUNTRYSIDE
        }
        return SceneSpec(scenery, terrain)
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = p2 - p1
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 6371.0 * 2 * asin(min(1.0, sqrt(a)))
    }
}
