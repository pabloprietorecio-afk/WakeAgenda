package com.wakeagenda.app.weather

import com.wakeagenda.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Tipo de sitio que se puede sugerir; cada uno sabe cómo buscarse en Google Places y en OpenStreetMap. */
enum class PlaceKind(val googleTypes: List<String>, val osmFilters: List<String>) {
    RESTAURANT(listOf("restaurant"), listOf("[\"amenity\"=\"restaurant\"]")),
    CAFE(listOf("cafe", "bakery"), listOf("[\"amenity\"=\"cafe\"]", "[\"shop\"=\"pastry\"]", "[\"shop\"=\"bakery\"]")),
    LEISURE(listOf("movie_theater", "bowling_alley"), listOf("[\"amenity\"=\"cinema\"]", "[\"leisure\"=\"bowling_alley\"]")),
    CULTURE(listOf("museum", "art_gallery"), listOf("[\"tourism\"=\"museum\"]", "[\"tourism\"=\"gallery\"]")),
    NATURE(listOf("park"), listOf("[\"leisure\"=\"park\"]")),
    WELLNESS(listOf("spa"), listOf("[\"leisure\"=\"sauna\"]", "[\"amenity\"=\"spa\"]", "[\"shop\"=\"massage\"]")),
    GIFTS(listOf("florist", "gift_shop", "book_store"), listOf("[\"shop\"=\"florist\"]", "[\"shop\"=\"gift\"]", "[\"shop\"=\"books\"]")),
    NIGHTLIFE(listOf("bar", "night_club"), listOf("[\"amenity\"=\"bar\"]", "[\"amenity\"=\"pub\"]", "[\"amenity\"=\"nightclub\"]")),
    GETAWAY(listOf("lodging"), listOf("[\"tourism\"=\"hotel\"]", "[\"tourism\"=\"guest_house\"]", "[\"tourism\"=\"hostel\"]")),
}

data class NearbyPlace(
    val name: String,
    val address: String,
    val rating: Double?,
    val ratingCount: Int?,
    val distanceMeters: Int,
    val latitude: Double,
    val longitude: Double,
)

enum class NearbySource { GOOGLE, OPENSTREETMAP }

sealed interface NearbyResult {
    data class Success(
        val places: List<NearbyPlace>,
        val source: NearbySource,
        /** true si se pidió Google y falló (clave inválida, cuota...) y se usó OpenStreetMap. */
        val googleFailed: Boolean = false,
    ) : NearbyResult

    data object Empty : NearbyResult
    /** [detail] dice qué servidor falló y con qué error, para poder diagnosticarlo. */
    data class NetworkError(val detail: String = "") : NearbyResult
}

/**
 * Sitios cercanos. Con clave de Google Places (BuildConfig.PLACES_API_KEY) devuelve los mejor
 * valorados. Sin clave, o si Google falla, usa OpenStreetMap/Overpass: cercanos, pero SIN valoraciones
 * (OpenStreetMap no las tiene).
 */
@Singleton
class NearbyPlacesService @Inject constructor() {

    val hasGoogleKey: Boolean get() = BuildConfig.PLACES_API_KEY.isNotBlank()

    suspend fun search(kind: PlaceKind, lat: Double, lon: Double): NearbyResult = withContext(Dispatchers.IO) {
        var googleFailed = false
        if (hasGoogleKey) {
            try {
                val places = searchGoogle(kind, lat, lon)
                if (places.isNotEmpty()) return@withContext NearbyResult.Success(places, NearbySource.GOOGLE)
            } catch (e: Exception) {
                googleFailed = true
            }
        }
        val failures = mutableListOf<String>()
        // 1) Nominatim (OpenStreetMap): rápido y estable. 2) Overpass, solo de respaldo (sus servidores públicos se saturan).
        try {
            val places = searchNominatim(kind, lat, lon)
            if (places.isNotEmpty()) return@withContext NearbyResult.Success(places, NearbySource.OPENSTREETMAP, googleFailed)
            return@withContext NearbyResult.Empty
        } catch (e: Exception) {
            failures += "nominatim: ${e.message ?: e.javaClass.simpleName}"
        }
        try {
            val places = searchOsm(kind, lat, lon)
            if (places.isEmpty()) NearbyResult.Empty
            else NearbyResult.Success(places, NearbySource.OPENSTREETMAP, googleFailed)
        } catch (e: Exception) {
            failures += e.message.orEmpty()
            NearbyResult.NetworkError(failures.joinToString(" · "))
        }
    }

    // --- Nominatim (OpenStreetMap) -------------------------------------------------------------

    private fun searchNominatim(kind: PlaceKind, lat: Double, lon: Double): List<NearbyPlace> {
        val dLat = 0.03
        val dLon = 0.03 / cos(Math.toRadians(lat)).coerceAtLeast(0.2)
        val box = "${lon - dLon},${lat + dLat},${lon + dLon},${lat - dLat}"
        val found = mutableListOf<NearbyPlace>()
        var lastError: Exception? = null
        var answered = false
        for ((index, term) in nominatimTerms(kind).withIndex()) {
            if (index > 0) Thread.sleep(1_100) // política de uso de Nominatim: 1 petición por segundo
            val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=20&bounded=1&addressdetails=1" +
                "&accept-language=${com.wakeagenda.app.i18n.LanguageManager.currentOrDefault().tag}&viewbox=$box&q=${URLEncoder.encode(term, "UTF-8")}"
            try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} (Android)")
                }
                try {
                    if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
                    val array = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                    answered = true
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        val name = item.optString("name").trim()
                        if (name.isBlank() || !isPlausibleName(name) || !isAcceptable(kind, item.optString("category"), item.optString("type"))) continue
                        val plat = item.getString("lat").toDouble()
                        val plon = item.getString("lon").toDouble()
                        val addr = item.optJSONObject("address")
                        val street = listOf(addr?.optString("road").orEmpty(), addr?.optString("house_number").orEmpty())
                            .filter { it.isNotBlank() }.joinToString(" ")
                        val town = listOf("city", "town", "village", "municipality").map { addr?.optString(it).orEmpty() }.firstOrNull { it.isNotBlank() }.orEmpty()
                        found += NearbyPlace(name, listOf(street, town).filter { it.isNotBlank() }.joinToString(", "), null, null, distance(lat, lon, plat, plon), plat, plon)
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (!answered) throw lastError ?: IllegalStateException("sin respuesta")
        return found.distinctBy { it.name to it.distanceMeters / 50 }.sortedBy { it.distanceMeters }.take(10)
    }

    // --- Google Places API (New): Nearby Search ------------------------------------------------

    private fun searchGoogle(kind: PlaceKind, lat: Double, lon: Double): List<NearbyPlace> {
        val body = JSONObject()
            .put("includedTypes", JSONArray(kind.googleTypes))
            .put("maxResultCount", 20)
            .put("languageCode", com.wakeagenda.app.i18n.LanguageManager.currentOrDefault().tag)
            .put(
                "locationRestriction",
                JSONObject().put(
                    "circle",
                    JSONObject()
                        .put("center", JSONObject().put("latitude", lat).put("longitude", lon))
                        .put("radius", 3000.0),
                ),
            )
        val connection = (URL("https://places.googleapis.com/v1/places:searchNearby").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("X-Goog-Api-Key", BuildConfig.PLACES_API_KEY)
            setRequestProperty(
                "X-Goog-FieldMask",
                "places.displayName,places.formattedAddress,places.rating,places.userRatingCount,places.location",
            )
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val array = json.optJSONArray("places") ?: return emptyList()
            val parsed = (0 until array.length()).mapNotNull { i ->
                val p = array.getJSONObject(i)
                val loc = p.optJSONObject("location") ?: return@mapNotNull null
                val plat = loc.getDouble("latitude")
                val plon = loc.getDouble("longitude")
                NearbyPlace(
                    name = p.optJSONObject("displayName")?.optString("text").orEmpty().ifBlank { return@mapNotNull null },
                    address = p.optString("formattedAddress"),
                    rating = if (p.has("rating")) p.getDouble("rating") else null,
                    ratingCount = if (p.has("userRatingCount")) p.getInt("userRatingCount") else null,
                    distanceMeters = distance(lat, lon, plat, plon),
                    latitude = plat,
                    longitude = plon,
                )
            }
            // Mejor valorados primero: media bayesiana para que 5,0 con 2 opiniones no gane a 4,7 con 800.
            return parsed.sortedByDescending { score(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun score(place: NearbyPlace): Double {
        val rating = place.rating ?: return -1.0
        val count = (place.ratingCount ?: 0).toDouble()
        return (count * rating + PRIOR_WEIGHT * PRIOR_RATING) / (count + PRIOR_WEIGHT)
    }

    // --- OpenStreetMap / Overpass --------------------------------------------------------------

    /** Servidores públicos de Overpass: si el principal está saturado se prueba el siguiente. */
    private val overpassServers = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
    )

    private fun searchOsm(kind: PlaceKind, lat: Double, lon: Double): List<NearbyPlace> {
        var lastError = ""
        var anyAnswered = false
        for (radius in listOf(1_500, 4_000)) {
            for (server in overpassServers) {
                try {
                    val places = overpass(server, kind, lat, lon, radius)
                    anyAnswered = true
                    if (places.isNotEmpty()) return places
                    break // este servidor respondió sin resultados: se amplía el radio
                } catch (e: Exception) {
                    lastError = "${server.substringAfter("//").substringBefore("/")}: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
        if (!anyAnswered) error(lastError)
        return emptyList()
    }

    private fun overpass(server: String, kind: PlaceKind, lat: Double, lon: Double, radius: Int): List<NearbyPlace> {
        val filters = kind.osmFilters.joinToString("") { "nwr$it[\"name\"](around:$radius,$lat,$lon);" }
        val query = "[out:json][timeout:15];($filters);out center 60;"
        val connection = (URL(server).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 7_000
            readTimeout = 18_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} (Android)")
        }
        try {
            connection.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val elements = json.optJSONArray("elements") ?: return emptyList()
            return (0 until elements.length()).mapNotNull { i ->
                val e = elements.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: return@mapNotNull null
                val name = tags.optString("name").ifBlank { return@mapNotNull null }
                if (!isPlausibleName(name)) return@mapNotNull null
                val (plat, plon) = when {
                    e.has("lat") && e.has("lon") -> e.getDouble("lat") to e.getDouble("lon")
                    e.optJSONObject("center") != null -> e.getJSONObject("center").let { it.getDouble("lat") to it.getDouble("lon") }
                    else -> return@mapNotNull null
                }
                val address = listOf(
                    listOf(tags.optString("addr:street"), tags.optString("addr:housenumber")).filter { it.isNotBlank() }.joinToString(" "),
                    tags.optString("addr:city"),
                ).filter { it.isNotBlank() }.joinToString(", ")
                NearbyPlace(name, address, null, null, distance(lat, lon, plat, plon), plat, plon)
            }.distinctBy { it.name to it.distanceMeters / 50 }.sortedBy { it.distanceMeters }.take(10)
        } finally {
            connection.disconnect()
        }
    }

    private fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return (r * 2 * atan2(sqrt(a), sqrt(1 - a))).roundToInt()
    }

    companion object {
        private const val PRIOR_RATING = 4.0
        private const val PRIOR_WEIGHT = 20.0

        /** Palabras con las que se pregunta a Nominatim para cada tipo de plan. */
        fun nominatimTerms(kind: PlaceKind): List<String> = when (com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()) {
            com.wakeagenda.app.i18n.AppLanguage.ES -> when (kind) {
                PlaceKind.RESTAURANT -> listOf("restaurante")
                PlaceKind.CAFE -> listOf("cafetería", "pastelería")
                PlaceKind.LEISURE -> listOf("cine", "teatro", "bolera")
                PlaceKind.CULTURE -> listOf("museo")
                PlaceKind.NATURE -> listOf("parque")
                PlaceKind.WELLNESS -> listOf("spa", "masajes")
                PlaceKind.GIFTS -> listOf("floristería", "tienda de regalos")
                PlaceKind.NIGHTLIFE -> listOf("bar")
                PlaceKind.GETAWAY -> listOf("hotel")
            }
            com.wakeagenda.app.i18n.AppLanguage.EN -> when (kind) {
                PlaceKind.RESTAURANT -> listOf("restaurant")
                PlaceKind.CAFE -> listOf("cafe", "bakery")
                PlaceKind.LEISURE -> listOf("cinema", "theatre", "bowling")
                PlaceKind.CULTURE -> listOf("museum")
                PlaceKind.NATURE -> listOf("park")
                PlaceKind.WELLNESS -> listOf("spa", "massage")
                PlaceKind.GIFTS -> listOf("florist", "gift shop")
                PlaceKind.NIGHTLIFE -> listOf("bar")
                PlaceKind.GETAWAY -> listOf("hotel")
            }
            com.wakeagenda.app.i18n.AppLanguage.FR -> when (kind) {
                PlaceKind.RESTAURANT -> listOf("restaurant")
                PlaceKind.CAFE -> listOf("café", "pâtisserie")
                PlaceKind.LEISURE -> listOf("cinéma", "théâtre", "bowling")
                PlaceKind.CULTURE -> listOf("musée")
                PlaceKind.NATURE -> listOf("parc")
                PlaceKind.WELLNESS -> listOf("spa", "massage")
                PlaceKind.GIFTS -> listOf("fleuriste", "boutique de cadeaux")
                PlaceKind.NIGHTLIFE -> listOf("bar")
                PlaceKind.GETAWAY -> listOf("hôtel")
            }
            com.wakeagenda.app.i18n.AppLanguage.DE -> when (kind) {
                PlaceKind.RESTAURANT -> listOf("Restaurant")
                PlaceKind.CAFE -> listOf("Café", "Konditorei")
                PlaceKind.LEISURE -> listOf("Kino", "Theater", "Bowling")
                PlaceKind.CULTURE -> listOf("Museum")
                PlaceKind.NATURE -> listOf("Park")
                PlaceKind.WELLNESS -> listOf("Spa", "Massage")
                PlaceKind.GIFTS -> listOf("Blumenladen", "Geschenkeladen")
                PlaceKind.NIGHTLIFE -> listOf("Bar")
                PlaceKind.GETAWAY -> listOf("Hotel")
            }
            com.wakeagenda.app.i18n.AppLanguage.IT -> when (kind) {
                PlaceKind.RESTAURANT -> listOf("ristorante")
                PlaceKind.CAFE -> listOf("caffè", "pasticceria")
                PlaceKind.LEISURE -> listOf("cinema", "teatro", "bowling")
                PlaceKind.CULTURE -> listOf("museo")
                PlaceKind.NATURE -> listOf("parco")
                PlaceKind.WELLNESS -> listOf("spa", "massaggi")
                PlaceKind.GIFTS -> listOf("fioraio", "negozio di regali")
                PlaceKind.NIGHTLIFE -> listOf("bar")
                PlaceKind.GETAWAY -> listOf("hotel")
            }
            com.wakeagenda.app.i18n.AppLanguage.JA -> when (kind) {
                PlaceKind.RESTAURANT -> listOf("レストラン")
                PlaceKind.CAFE -> listOf("カフェ", "ケーキ屋")
                PlaceKind.LEISURE -> listOf("映画館", "劇場", "ボウリング")
                PlaceKind.CULTURE -> listOf("博物館", "美術館")
                PlaceKind.NATURE -> listOf("公園")
                PlaceKind.WELLNESS -> listOf("スパ", "マッサージ")
                PlaceKind.GIFTS -> listOf("花屋", "雑貨屋")
                PlaceKind.NIGHTLIFE -> listOf("バー")
                PlaceKind.GETAWAY -> listOf("ホテル")
            }
        }

        private val acceptedTypes: Map<PlaceKind, Set<String>> = mapOf(
            PlaceKind.RESTAURANT to setOf("amenity/restaurant"),
            PlaceKind.CAFE to setOf("amenity/cafe", "shop/pastry", "shop/bakery"),
            PlaceKind.LEISURE to setOf("amenity/cinema", "amenity/theatre", "leisure/bowling_alley", "leisure/escape_game", "leisure/miniature_golf", "leisure/ice_rink"),
            PlaceKind.CULTURE to setOf("tourism/museum", "tourism/gallery"),
            PlaceKind.NATURE to setOf("leisure/park"),
            PlaceKind.WELLNESS to setOf("shop/massage", "leisure/sauna", "amenity/spa"),
            PlaceKind.GIFTS to setOf("shop/florist", "shop/gift", "shop/books"),
            PlaceKind.NIGHTLIFE to setOf("amenity/bar", "amenity/pub", "amenity/nightclub"),
            PlaceKind.GETAWAY to setOf("tourism/hotel", "tourism/guest_house", "tourism/hostel"),
        )

        /** Palabras de negocios que no son un plan personal (productoras, alquiler de equipos, empresas…). */
        private val businessWords = listOf(
            "films", "producciones", "productora", "audiovisual", "alquiler", "rental", "estudios", "studios",
            "multimedia", "distribuc", "equipos", "servicios", "consultor", "ingenier", "s.l", "s.a.", "gestión",
            "production", "location de", "vermietung", "produktion", "noleggio", "produzioni", "gmbh", "s.r.l", "sarl",
        )

        /** Descarta nombres que delatan una empresa en lugar de un sitio al que ir por ocio. */
        fun isPlausibleName(name: String): Boolean {
            val n = name.lowercase()
            return businessWords.none { it in n }
        }

        /** Descarta resultados de otra clase (p. ej. una oficina llamada «SPA» o una bodega al buscar galerías). */
        fun isAcceptable(kind: PlaceKind, category: String, type: String): Boolean =
            "$category/$type" in acceptedTypes.getValue(kind)
    }
}
