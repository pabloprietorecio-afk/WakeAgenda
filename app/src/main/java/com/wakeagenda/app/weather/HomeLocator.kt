package com.wakeagenda.app.weather

import com.wakeagenda.app.data.prefs.HomePlace
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.tr
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Detecta con el GPS la ciudad y el país del usuario, sin que tenga que elegirlos. Alimenta el tiempo, las
 * noticias, la radio y las sugerencias. Si el usuario eligió su ciudad a mano («Más → Mi ciudad»), nunca la
 * sustituye. Se renueva como máximo cada 6 horas (o enseguida si todavía no hay ciudad).
 */
@Singleton
class HomeLocator @Inject constructor(
    private val prefs: UserPrefs,
    private val places: PlaceService,
) {
    suspend fun detect() {
        if (prefs.homeIsManual || !places.hasLocationPermission()) return
        val fresh = prefs.homePlace.value != null &&
            System.currentTimeMillis() - prefs.homeAutoDetectedAt < REFRESH_MS
        if (fresh) return
        val fix = places.currentLocation() ?: return
        val place = places.reverse(fix.latitude, fix.longitude)
        prefs.setAutoHomePlace(
            HomePlace(
                name = place?.name ?: tr("Tu ubicación", "Your location", "Ta position", "Dein Standort", "La tua posizione", "現在地"),
                latitude = fix.latitude,
                longitude = fix.longitude,
                countryCode = place?.countryCode.orEmpty(),
            ),
        )
    }

    private companion object {
        const val REFRESH_MS = 6 * 60 * 60 * 1000L
    }
}
