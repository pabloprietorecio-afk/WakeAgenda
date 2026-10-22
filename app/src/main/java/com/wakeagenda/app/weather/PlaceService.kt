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

/**
 * Búsqueda de lugares (autocompletado, Open-Meteo Geocoding: ciudades y poblaciones, no direcciones
 * ni negocios), ubicación actual del dispositivo y nombre del lugar a partir de coordenadas.
 */
@Singleton
class PlaceService @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val spanish = Locale.forLanguageTag("es-ES")

    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        try {
            val json = httpGetJson(
                "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query, "UTF-8")}" +
                    "&count=6&language=es&format=json",
            )
            val results = json.optJSONArray("results") ?: return@withContext emptyList()
            (0 until results.length()).map { results.getJSONObject(it) }.map {
                Place(
                    name = it.optString("name"),
                    region = it.optString("admin1"),
                    country = it.optString("country"),
                    latitude = it.getDouble("latitude"),
                    longitude = it.getDouble("longitude"),
                    countryCode = it.optString("country_code"),
                )
            }.distinctBy { it.label }
        } catch (e: Exception) {
            emptyList()
        }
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
