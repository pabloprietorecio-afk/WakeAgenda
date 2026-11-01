package com.wakeagenda.app.weather

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Qué es cada sugerencia (decide el icono y si tiene sentido «completarla» con el número). */
enum class AddressKind { ADDRESS, STREET, POI, CITY }

/** De dónde sale la sugerencia: los datos de OpenStreetMap exigen mostrar su atribución. */
enum class AddressSource { OPENSTREETMAP, DEVICE }

/**
 * Dirección sugerida mientras se escribe.
 * [title] es la línea grande («Calle de Alcalá, 45» o «Museo del Prado») y [subtitle] la pequeña («28014 Madrid, España»).
 * [fullAddress] es lo que se guarda en el evento y se manda a Google Maps / Waze.
 */
data class AddressSuggestion(
    val title: String,
    val subtitle: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double,
    val city: String,
    val region: String,
    val country: String,
    val countryCode: String,
    val kind: AddressKind,
    val source: AddressSource,
    /** Tipo de sitio en OpenStreetMap («restaurant», «museum»…), para elegir el icono. */
    val poiType: String = "",
) {
    /** Lugar para el tiempo y las noticias: lo que importa son las coordenadas y el país. */
    fun toPlace(): Place = Place(city.ifBlank { title }, region, country, latitude, longitude, countryCode)
}

/** Resultado de una búsqueda: [offline] si no se pudo consultar ningún servicio (sin red). */
data class AddressSearchResult(val items: List<AddressSuggestion>, val offline: Boolean = false)

/**
 * Autocompletado de direcciones completas (calle, número, sitio o población).
 *
 * - Fuente principal: Photon (komoot), gratuito, sin clave y pensado para «buscar mientras se escribe» con datos de
 *   OpenStreetMap. Su servidor público pide un uso razonable, así que se espera a que el usuario pare de teclear,
 *   se exigen 3 letras y se guardan en memoria las últimas búsquedas.
 * - Respaldo: el Geocoder del sistema (en móviles con Google Play usa los datos de Google). Se usa si Photon falla
 *   o no da resultados, y cuando se escribe un número de portal que OpenStreetMap no tiene.
 *
 * Nominatim NO se usa aquí: su política prohíbe expresamente el autocompletado desde el cliente.
 */
@Singleton
class AddressSearchService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPrefs,
) {
    private val localityCache = HashMap<String, Pair<Double, Double>>()
    private val cache = object : LinkedHashMap<String, List<AddressSuggestion>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<AddressSuggestion>>?): Boolean = size > 30
    }

    suspend fun suggest(query: String): AddressSearchResult = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < MIN_CHARS) return@withContext AddressSearchResult(emptyList())
        val key = LanguageManager.currentOrDefault().name + "|" + searchKey(q)
        synchronized(cache) { cache[key] }?.let { return@withContext AddressSearchResult(it) }

        val parsed = AddressQueries.parse(q)
        val variants = AddressQueries.variants(q, parsed)
        val wantsNumber = parsed.number.isNotBlank()

        coroutineScope {
            // La localidad escrita («…, Córdoba») sitúa la búsqueda allí en vez de en la ciudad del usuario.
            val bias = async { if (parsed.locality.isNotBlank()) localityCenter(parsed.locality) else null }
            // El Geocoder del sistema (datos de Google) entiende bien «Nogal 8, Córdoba»; con número se consulta siempre.
            val device = async { if (wantsNumber) variants.flatMap { geocoder(it, 4) } else emptyList() }

            val center = bias.await()
            var osm: List<AddressSuggestion>? = try {
                photonSearch(variants.first(), center = center)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            // Si no sale ninguna calle con ese nombre, se prueba con «Calle …» delante.
            val key1 = parsed.keyWord
            fun hasStreet(list: List<AddressSuggestion>?) = key1.isEmpty() || list.orEmpty().any {
                (it.kind == AddressKind.ADDRESS || it.kind == AddressKind.STREET) && AddressQueries.fold(it.title).contains(key1)
            }
            if (!hasStreet(osm) && variants.size > 1) {
                val extra = try {
                    photonSearch(variants[1], center = center)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
                osm = osm.orEmpty() + extra
            }
            val deviceItems = device.await()
            val items = rank(osm.orEmpty(), deviceItems, parsed, center)
            if (items.isNotEmpty()) synchronized(cache) { cache[key] = items }
            AddressSearchResult(items, offline = osm == null && deviceItems.isEmpty())
        }
    }

    /**
     * Orden final: con número de portal, primero las direcciones exactas (Google, luego OpenStreetMap), después las
     * calles con el número añadido («Calle El Nogal, 8») y el resto; las de la localidad escrita van antes.
     */
    private fun rank(
        osm: List<AddressSuggestion>,
        device: List<AddressSuggestion>,
        parsed: ParsedAddress,
        center: Pair<Double, Double>?,
    ): List<AddressSuggestion> {
        val wantsNumber = parsed.number.isNotBlank()
        val streets = if (wantsNumber) (osm + device).filter { it.kind == AddressKind.STREET }.map { withNumber(it, parsed.number) } else emptyList()
        val exact = (device + osm).filter { it.kind == AddressKind.ADDRESS }
        val rest = (osm + device).filter { it.kind != AddressKind.ADDRESS }
        val ordered = if (wantsNumber) exact + streets + rest else osm + device
        val locality = AddressQueries.fold(parsed.locality)
        val inLocality = { s: AddressSuggestion ->
            locality.isNotEmpty() && (AddressQueries.fold(s.city).contains(locality) || AddressQueries.fold(s.fullAddress).contains(locality))
        }
        val distinct = ordered.distinctBy { searchKey(it.title) + "|" + searchKey(it.city) }
        // Estable: las de la localidad escrita primero; si no se escribió, las más cercanas al centro de búsqueda.
        val sorted = if (locality.isNotEmpty()) distinct.sortedBy { if (inLocality(it)) 0 else 1 } else distinct
        return sorted.take(MAX_RESULTS)
    }

    /** Una calle sin número de portal en OpenStreetMap se ofrece igualmente con el número que escribió el usuario. */
    private fun withNumber(street: AddressSuggestion, number: String): AddressSuggestion {
        val cc = street.countryCode
        val title = formatStreet(street.title, number, cc)
        val full = street.fullAddress.replaceFirst(street.title, title)
        return street.copy(title = title, fullAddress = full, kind = AddressKind.ADDRESS)
    }

    /** Centro de una población (para sesgar la búsqueda de calles hacia ella). */
    private suspend fun localityCenter(name: String): Pair<Double, Double>? {
        val k = searchKey(name)
        synchronized(localityCache) { localityCache[k] }?.let { return it.takeIf { c -> c.first != 0.0 || c.second != 0.0 } }
        val found = runCatching { photonSearch(name, limit = 3, center = null, bias = false) }.getOrNull()
            ?.firstOrNull { it.kind == AddressKind.CITY }
            ?.let { it.latitude to it.longitude }
            ?: geocoder(name, 1).firstOrNull()?.let { it.latitude to it.longitude }
        synchronized(localityCache) { localityCache[k] = found ?: (0.0 to 0.0) }
        return found
    }

    /** Coordenadas de un texto libre (lo que el usuario escribió tal cual): primero el Geocoder, luego Photon. */
    suspend fun geocode(text: String): AddressSuggestion? = withContext(Dispatchers.IO) {
        val q = text.trim()
        if (q.isBlank()) return@withContext null
        geocoder(q, 1).firstOrNull() ?: try {
            photonSearch(q, limit = 1).firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Dirección (calle y número) de unas coordenadas, para «Usar mi ubicación». */
    suspend fun reverse(lat: Double, lon: Double): AddressSuggestion? = withContext(Dispatchers.IO) {
        geocoderReverse(lat, lon) ?: try {
            photonReverse(lat, lon)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- Photon (OpenStreetMap)

    private fun photonSearch(
        q: String,
        limit: Int = 10,
        center: Pair<Double, Double>? = null,
        /** false: sin sesgo de cercanía (para buscar una población por su nombre). */
        bias: Boolean = true,
    ): List<AddressSuggestion> {
        // Sesgo: la localidad escrita si hay; si no, la ciudad del usuario.
        val point = center ?: if (bias) prefs.homePlace.value?.let { it.latitude to it.longitude } else null
        val biasParams = point?.let {
            "&lat=" + String.format(Locale.US, "%.4f", it.first) + "&lon=" + String.format(Locale.US, "%.4f", it.second)
        }.orEmpty()
        val base = "$PHOTON/api/?q=" + URLEncoder.encode(q, "UTF-8") + "&limit=$limit" + biasParams
        val lang = photonLanguage()
        val json = if (lang != null) {
            // Si el servidor no admite el idioma, se repite sin él (devuelve los nombres locales).
            runCatching { get("$base&lang=$lang") }.getOrNull() ?: get(base)
        } else {
            get(base)
        }
        return parseFeatures(json)
    }

    private fun photonReverse(lat: Double, lon: Double): AddressSuggestion? {
        val url = "$PHOTON/reverse?lat=" + String.format(Locale.US, "%.6f", lat) +
            "&lon=" + String.format(Locale.US, "%.6f", lon) + "&limit=1"
        val lang = photonLanguage()
        val json = if (lang != null) runCatching { get("$url&lang=$lang") }.getOrNull() ?: get(url) else get(url)
        return parseFeatures(json).firstOrNull()
    }

    /** El servidor público de Photon solo traduce a inglés, alemán y francés; en español e italiano da los nombres locales. */
    private fun photonLanguage(): String? = when (LanguageManager.currentOrDefault()) {
        AppLanguage.EN -> "en"
        AppLanguage.DE -> "de"
        AppLanguage.FR -> "fr"
        else -> null
    }

    private fun get(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} (Android; com.wakeagenda.app)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun parseFeatures(json: JSONObject): List<AddressSuggestion> {
        val features = json.optJSONArray("features") ?: return emptyList()
        return (0 until features.length()).mapNotNull { i ->
            val feature = features.optJSONObject(i) ?: return@mapNotNull null
            val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            if (coords.length() < 2) return@mapNotNull null
            val p = feature.optJSONObject("properties") ?: return@mapNotNull null
            fromPhoton(p, lat = coords.optDouble(1), lon = coords.optDouble(0))
        }
    }

    private fun fromPhoton(p: JSONObject, lat: Double, lon: Double): AddressSuggestion? {
        if (lat.isNaN() || lon.isNaN()) return null
        fun s(key: String) = p.optString(key, "").trim()
        val type = s("type")
        // Países, comunidades y provincias no son un destino útil para una cita.
        if (type == "country" || type == "state" || type == "county") return null
        val name = s("name")
        val street = s("street")
        val number = s("housenumber")
        val postcode = s("postcode")
        val city = s("city").ifBlank { s("locality") }.ifBlank { s("district") }
        val region = s("state")
        val country = s("country")
        val cc = s("countrycode").uppercase(Locale.ROOT)
        val osmKey = s("osm_key")
        val osmValue = s("osm_value")

        val kind = when {
            type == "city" || type == "district" || type == "locality" || osmKey == "place" -> AddressKind.CITY
            type == "street" || osmKey == "highway" -> AddressKind.STREET
            name.isNotBlank() && osmKey in POI_KEYS -> AddressKind.POI
            number.isNotBlank() -> AddressKind.ADDRESS
            name.isNotBlank() -> AddressKind.POI
            else -> return null
        }
        val streetLine = when {
            street.isNotBlank() && number.isNotBlank() -> formatStreet(street, number, cc)
            street.isNotBlank() -> street
            kind == AddressKind.STREET -> name
            else -> ""
        }
        val title = when (kind) {
            AddressKind.ADDRESS -> streetLine.ifBlank { name }
            AddressKind.STREET -> name.ifBlank { street }
            AddressKind.POI -> name
            AddressKind.CITY -> name.ifBlank { city }
        }.ifBlank { return null }
        val placeLine = listOf(postcode, city).filter { it.isNotBlank() }.joinToString(" ")
        val subtitleParts = when (kind) {
            AddressKind.POI -> listOf(streetLine, placeLine, country)
            AddressKind.CITY -> listOf(region, country)
            else -> listOf(placeLine, country)
        }
        val subtitle = subtitleParts.filter { it.isNotBlank() && it != title }.distinct().joinToString(", ")
        val full = (listOf(title) + subtitleParts).filter { it.isNotBlank() }.distinct().joinToString(", ")
        return AddressSuggestion(
            title = title, subtitle = subtitle, fullAddress = full,
            latitude = lat, longitude = lon,
            city = if (kind == AddressKind.CITY) title else city, region = region, country = country, countryCode = cc,
            kind = kind, source = AddressSource.OPENSTREETMAP, poiType = osmValue,
        )
    }

    // ---------------------------------------------------------------- Geocoder del sistema

    private suspend fun geocoder(q: String, max: Int): List<AddressSuggestion> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context, com.wakeagenda.app.i18n.appLocale())
        val addresses: List<Address> = try {
            if (Build.VERSION.SDK_INT >= 33) {
                withTimeoutOrNull(6_000) {
                    suspendCancellableCoroutine<List<Address>> { cont ->
                        geocoder.getFromLocationName(q, max, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.toList())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        })
                    }
                } ?: emptyList()
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(q, max)?.toList() ?: emptyList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        return addresses.mapNotNull(::fromAddress)
    }

    private suspend fun geocoderReverse(lat: Double, lon: Double): AddressSuggestion? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, com.wakeagenda.app.i18n.appLocale())
        val address: Address? = try {
            if (Build.VERSION.SDK_INT >= 33) {
                withTimeoutOrNull(6_000) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        // Se conservan las coordenadas del GPS (más exactas que el centro de la dirección).
        return address?.let(::fromAddress)?.copy(latitude = lat, longitude = lon)
    }

    private fun fromAddress(a: Address): AddressSuggestion? {
        if (!a.hasLatitude() || !a.hasLongitude()) return null
        val street = a.thoroughfare.orEmpty()
        val number = a.subThoroughfare.orEmpty()
        val cc = a.countryCode.orEmpty().uppercase(Locale.ROOT)
        val city = a.locality ?: a.subAdminArea ?: ""
        val feature = a.featureName.orEmpty()
        val kind = when {
            street.isNotBlank() && number.isNotBlank() -> AddressKind.ADDRESS
            street.isNotBlank() -> AddressKind.STREET
            feature.isNotBlank() && feature != city && feature != a.adminArea && feature != a.countryName -> AddressKind.POI
            city.isNotBlank() -> AddressKind.CITY
            else -> return null
        }
        val title = when (kind) {
            AddressKind.ADDRESS -> formatStreet(street, number, cc)
            AddressKind.STREET -> street
            AddressKind.POI -> feature
            AddressKind.CITY -> city
        }
        val placeLine = listOfNotNull(a.postalCode, city.ifBlank { null }).joinToString(" ")
        val subtitle = when (kind) {
            AddressKind.CITY -> listOf(a.adminArea.orEmpty(), a.countryName.orEmpty())
            else -> listOf(placeLine, a.countryName.orEmpty())
        }.filter { it.isNotBlank() && it != title }.distinct().joinToString(", ")
        // La línea completa que da el propio Geocoder es la más fiable para mandar a Google Maps.
        val full = a.getAddressLine(0)?.takeIf { it.isNotBlank() }
            ?: listOf(title, subtitle).filter { it.isNotBlank() }.joinToString(", ")
        return AddressSuggestion(
            title = title, subtitle = subtitle, fullAddress = full,
            latitude = a.latitude, longitude = a.longitude,
            city = city, region = a.adminArea.orEmpty(), country = a.countryName.orEmpty(), countryCode = cc,
            kind = kind, source = AddressSource.DEVICE,
        )
    }

    private companion object {
        const val PHOTON = "https://photon.komoot.io"
        const val MIN_CHARS = 3
        const val MAX_RESULTS = 8
        val POI_KEYS = setOf("amenity", "shop", "tourism", "leisure", "office", "craft", "healthcare", "historic", "sport", "aeroway", "railway", "public_transport")
        /** Países donde el número va delante de la calle («10 Downing Street», «45 rue de Rivoli»). */
        val NUMBER_FIRST = setOf("FR", "BE", "LU", "GB", "IE", "US", "CA", "AU", "NZ")
        /** Países donde se escribe «Calle Mayor, 5» (con coma). */
        val COMMA_STYLE = setOf("ES", "PT", "IT", "AR", "MX", "CL", "CO", "PE", "UY", "VE", "EC", "BO", "PY", "CR", "DO", "GT", "HN", "NI", "PA", "SV", "CU")

        fun formatStreet(street: String, number: String, cc: String): String = when (cc) {
            in NUMBER_FIRST -> "$number $street"
            in COMMA_STYLE -> "$street, $number"
            else -> "$street $number"
        }

        fun searchKey(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT).trim()
    }
}
