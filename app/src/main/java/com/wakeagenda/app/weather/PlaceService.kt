package com.wakeagenda.app.weather

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

data class Place(
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    /** Código ISO del país («ES»), vacío si no se conoce; sirve para elegir los diarios de la zona. */
    val countryCode: String = "",
) {
    /** «Madrid, Comunidad de Madrid, España» (sin repetir partes). */
    val label: String get() = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
    val subtitle: String get() = listOf(region, country).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")
}

internal fun httpGetJson(url: String): JSONObject {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
    }
    try {
        if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
        return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

/** Zonas (islas, provincias) de una búsqueda a las que se busca su población principal; cada una son 2-3 consultas más. */
private const val MAX_AREAS = 2

/**
 * Búsqueda de poblaciones (Geocoder del sistema), ubicación actual del dispositivo y nombre del lugar a partir de coordenadas.
 */
@Singleton
class PlaceService @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val spanish: Locale get() = com.wakeagenda.app.i18n.appLocale()

    /**
     * Busca poblaciones por nombre con el Geocoder del sistema (sin claves ni servicios de terceros). Si el resultado es
     * una zona y no una población (una isla, una provincia), se devuelve su población principal: el centro de la zona
     * puede caer en plena montaña (el de Tenerife, en el Teide a unos 2.500 m) y su tiempo no sería el de la zona.
     */
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !Geocoder.isPresent()) return@withContext emptyList()
        val geocoder = Geocoder(context, spanish)
        val places = ArrayList<Place>()
        var areas = 0
        for (a in geocode(geocoder, query, 8)) {
            if (!a.hasLatitude() || !a.hasLongitude()) continue
            val town = a.locality
            if (town != null) {
                places += placeOf(a, town)
                continue
            }
            // Solo poblaciones o zonas con provincia: se descartan calles, portales y países sueltos.
            val province = a.subAdminArea ?: continue
            val resolved = if (areas++ < MAX_AREAS) townForArea(geocoder, a, province) else null
            places += resolved ?: placeOf(a, a.featureName.takeIf { AreaTowns.isName(it) } ?: province)
        }
        places.distinctBy { it.label }.take(6)
    }

    /**
     * Población que representa a la zona [area] (sin «locality»): ella misma si en su punto está la población de su
     * mismo nombre; si no, la población principal cercana que aparece al buscar su provincia o su comunidad. null si
     * no se encuentra ninguna a menos de [AreaTowns.MAX_KM].
     */
    private suspend fun townForArea(geocoder: Geocoder, area: Address, province: String): Place? {
        val own = area.featureName.takeIf { AreaTowns.isName(it) }
        if (own != null) {
            val here = reverseAddress(geocoder, area.latitude, area.longitude)?.locality
            if (here != null && AreaTowns.sameName(here, own)) return placeOf(area, own)
        }
        for (name in listOfNotNull(province, area.adminArea).distinct()) {
            val towns = geocode(geocoder, name, 5).filter { it.locality != null && it.hasLatitude() && it.hasLongitude() }
            val index = AreaTowns.pick(
                area.latitude,
                area.longitude,
                name,
                towns.map { AreaTowns.Candidate(it.locality, it.latitude, it.longitude) },
            ) ?: continue
            val town = towns[index]
            return placeOf(town, town.locality)
        }
        return null
    }

    private fun placeOf(a: Address, name: String): Place =
        Place(name, a.adminArea.orEmpty(), a.countryName.orEmpty(), a.latitude, a.longitude, a.countryCode.orEmpty())

    /** Direcciones para un nombre; lista vacía si no hay respuesta en 8 s o el Geocoder falla. */
    private suspend fun geocode(geocoder: Geocoder, name: String, max: Int): List<Address> = try {
        if (Build.VERSION.SDK_INT >= 33) {
            withTimeoutOrNull(8_000) {
                suspendCancellableCoroutine<List<Address>> { cont ->
                    geocoder.getFromLocationName(name, max, object : Geocoder.GeocodeListener {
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
            geocoder.getFromLocationName(name, max)?.toList() ?: emptyList()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    /** Dirección de unas coordenadas; null si no hay respuesta en 8 s o el Geocoder falla. */
    private suspend fun reverseAddress(geocoder: Geocoder, lat: Double, lon: Double): Address? = try {
        if (Build.VERSION.SDK_INT >= 33) {
            withTimeoutOrNull(8_000) {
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

    /** ¿Tiene la app permiso de ubicación (aproximada o precisa)? */
    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Ubicación actual; null si no hay permiso, el GPS/ubicación está apagado o no responde. */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        for (provider in providers) {
            val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            if (!enabled) continue
            val fix = runCatching {
                withTimeoutOrNull(10_000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) {
                            cont.resume(it)
                        }
                    }
                }
            }.getOrNull()
            if (fix != null) return fix
        }
        return runCatching {
            manager.getProviders(true)
                .mapNotNull { manager.getLastKnownLocation(it) }
                .maxByOrNull { it.time }
        }.getOrNull()
    }

    /** Nombre de la población para unas coordenadas (usa el Geocoder del sistema). */
    suspend fun reverse(lat: Double, lon: Double): Place? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val geocoder = Geocoder(context, spanish)
        val address: Address? = if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        cont.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        cont.resume(null)
                    }
                })
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
        }
        if (address == null) return@withContext null
        val name = address.locality ?: address.subAdminArea ?: address.adminArea
            ?: return@withContext null
        Place(name, address.adminArea.orEmpty(), address.countryName.orEmpty(), lat, lon, address.countryCode.orEmpty())
    }
}
