package com.wakeagenda.app.data.prefs

import android.content.Context
import com.wakeagenda.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Nombre de la ciudad guardada, leído sin inyección (p. ej. para sugerir la edición local de una radio). Misma clave
 * que KEY_HOME_NAME de [UserPrefs].
 */
fun storedHomeName(context: Context): String? =
    context.getSharedPreferences("wakeagenda_prefs", Context.MODE_PRIVATE).getString("home_name", null)

/** Ciudad elegida por el usuario. */
data class HomePlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String = "",
)

/** Preferencias locales sencillas del usuario: nombre, tema, imagen de perfil y ciudad. */
@Singleton
class UserPrefs @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("wakeagenda_prefs", Context.MODE_PRIVATE)

    private val _name = MutableStateFlow(prefs.getString(KEY_NAME, "").orEmpty())
    val name: StateFlow<String> = _name.asStateFlow()

    fun setName(value: String) {
        val clean = value.trim().take(30)
        prefs.edit().putString(KEY_NAME, clean).apply()
        _name.value = clean
    }

    /**
     * Si ya se vio la pantalla de bienvenida del primer arranque (idioma y ajustes). Una instalación nueva la
     * ve; quien ya usaba la app antes de que existiera (una actualización) no.
     */
    private val _onboardingDone = MutableStateFlow(readOnboardingDone(context))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    fun setOnboardingDone() {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        _onboardingDone.value = true
    }

    private fun readOnboardingDone(context: Context): Boolean {
        if (prefs.contains(KEY_ONBOARDING_DONE)) return prefs.getBoolean(KEY_ONBOARDING_DONE, true)
        // Primera lectura con esta versión. Instalación nueva: primera instalación y última actualización
        // coinciden. Si no coinciden, la app ya estaba en el móvil y no se muestra la bienvenida.
        val freshInstall = runCatching {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, !freshInstall).apply()
        return !freshInstall
    }

    /** Voz del resumen de la mañana y lectura de noticias; se recuerda entre alarmas. */
    private val _morningVoice = MutableStateFlow(prefs.getBoolean(KEY_MORNING_VOICE, true))
    val morningVoice: StateFlow<Boolean> = _morningVoice.asStateFlow()

    fun setMorningVoice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MORNING_VOICE, enabled).apply()
        _morningVoice.value = enabled
    }

    /** Avisos de alarma en el reloj vinculado (Wear OS); activado por defecto. */
    private val _watchAlerts = MutableStateFlow(prefs.getBoolean(KEY_WATCH_ALERTS, true))
    val watchAlerts: StateFlow<Boolean> = _watchAlerts.asStateFlow()

    fun setWatchAlerts(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WATCH_ALERTS, enabled).apply()
        _watchAlerts.value = enabled
    }

    /** Minutos máximos que insiste una alarma que no se apaga (0 = sin límite); ver [com.wakeagenda.app.alarm.RingLimit]. */
    private val _ringLimit = MutableStateFlow(prefs.getInt("ring_limit_minutes", com.wakeagenda.app.alarm.RingLimit.DEFAULT_MINUTES))
    val ringLimitMinutes: StateFlow<Int> = _ringLimit.asStateFlow()

    fun setRingLimitMinutes(minutes: Int) {
        prefs.edit().putInt("ring_limit_minutes", minutes).apply()
        _ringLimit.value = minutes
    }

    // Por defecto, tema claro (decisión de diseño inicial); el usuario puede elegir oscuro o automático.
    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.LIGHT.name).orEmpty()) }
            .getOrDefault(ThemeMode.LIGHT),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    /** Imagen de perfil: «» (ninguna), «emoji:🐶» o «photo:<marca>» (foto guardada en el móvil). */
    private val _avatar = MutableStateFlow(prefs.getString(KEY_AVATAR, "").orEmpty())
    val avatar: StateFlow<String> = _avatar.asStateFlow()

    fun setAvatar(value: String) {
        prefs.edit().putString(KEY_AVATAR, value).apply()
        _avatar.value = value
    }

    /** Ciudad del usuario: tiempo del inicio, sugerencia del día y noticias de la zona. */
    private val _homePlace = MutableStateFlow(readHomePlace())
    val homePlace: StateFlow<HomePlace?> = _homePlace.asStateFlow()

    /**
     * `true` si el usuario eligió su ciudad a mano (entonces nunca se sustituye). Quien ya tenía una ciudad
     * guardada antes de existir la detección automática se considera «manual».
     */
    val homeIsManual: Boolean
        get() = if (prefs.contains(KEY_HOME_MANUAL)) prefs.getBoolean(KEY_HOME_MANUAL, false) else _homePlace.value != null

    /** Cuándo se detectó por última vez la ciudad con el GPS (0 = nunca). */
    val homeAutoDetectedAt: Long get() = prefs.getLong(KEY_HOME_AUTO_AT, 0L)

    /** Si ya se pidió el permiso de ubicación al abrir la app (para no insistir en cada arranque). */
    var locationPermissionAsked: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_ASKED, false)
        set(value) { prefs.edit().putBoolean(KEY_LOCATION_ASKED, value).apply() }

    /** Guarda la ciudad detectada por GPS; no hace nada si el usuario eligió la suya a mano. */
    fun setAutoHomePlace(place: HomePlace) {
        if (homeIsManual) return
        prefs.edit()
            .putBoolean(KEY_HOME_MANUAL, false)
            .putLong(KEY_HOME_AUTO_AT, System.currentTimeMillis())
            .putString(KEY_HOME_NAME, place.name)
            .putString(KEY_HOME_LAT, place.latitude.toString())
            .putString(KEY_HOME_LON, place.longitude.toString())
            .putString(KEY_HOME_COUNTRY, place.countryCode)
            .apply()
        _homePlace.value = place
    }

    /** Ciudad elegida por el usuario (manual). Con `null` se vuelve a la detección automática. */
    fun setHomePlace(place: HomePlace?) {
        prefs.edit().apply {
            putBoolean(KEY_HOME_MANUAL, place != null)
            if (place == null) {
                remove(KEY_HOME_NAME).remove(KEY_HOME_LAT).remove(KEY_HOME_LON).remove(KEY_HOME_COUNTRY).remove(KEY_HOME_AUTO_AT)
            } else {
                putString(KEY_HOME_NAME, place.name)
                putString(KEY_HOME_LAT, place.latitude.toString())
                putString(KEY_HOME_LON, place.longitude.toString())
                putString(KEY_HOME_COUNTRY, place.countryCode)
            }
        }.apply()
        _homePlace.value = place
    }

    /** Canales de TV favoritos (por nombre). */
    private val _favoriteTv = MutableStateFlow(readSet(KEY_FAV_TV))
    val favoriteTv: StateFlow<Set<String>> = _favoriteTv.asStateFlow()

    fun toggleFavoriteTv(name: String) {
        val next = Favorites.toggle(_favoriteTv.value, name)
        prefs.edit().putStringSet(KEY_FAV_TV, next.toSet()).apply()
        _favoriteTv.value = next
    }

    /** Emisoras de radio favoritas (por nombre). */
    private val _favoriteRadio = MutableStateFlow(readSet(KEY_FAV_RADIO))
    val favoriteRadio: StateFlow<Set<String>> = _favoriteRadio.asStateFlow()

    fun toggleFavoriteRadio(name: String) {
        val next = Favorites.toggle(_favoriteRadio.value, name)
        prefs.edit().putStringSet(KEY_FAV_RADIO, next.toSet()).apply()
        _favoriteRadio.value = next
    }

    /** Última emisora de radio que sonó (por nombre), para ofrecerla en el coche aunque la app se haya cerrado. */
    val lastRadio: String? get() = prefs.getString(KEY_LAST_RADIO, null)

    fun setLastRadio(name: String) {
        if (name != lastRadio) prefs.edit().putString(KEY_LAST_RADIO, name).apply()
    }

    /** Calendarios del móvil (ids de CalendarContract) que se mantienen sincronizados con la agenda. */
    val calendarSyncIds: Set<Long>
        get() = readSet(KEY_CAL_IDS).mapNotNull { it.toLongOrNull() }.toSet()

    /** Si la agenda se actualiza sola desde esos calendarios (al abrir la app y mientras está abierta). */
    val calendarAutoSync: Boolean get() = prefs.getBoolean(KEY_CAL_AUTO, false)

    /** Cuándo terminó la última sincronización correcta con el calendario del móvil (0 = nunca). */
    val lastCalendarSyncAt: Long get() = prefs.getLong(KEY_CAL_LAST_AT, 0L)

    fun setCalendarSync(ids: Set<Long>, auto: Boolean) {
        prefs.edit()
            .putStringSet(KEY_CAL_IDS, ids.map { it.toString() }.toSet())
            .putBoolean(KEY_CAL_AUTO, auto)
            .apply()
    }

    /** Calendarios del móvil marcados la última vez que se guardó un evento; null = nunca se ha elegido. */
    val lastEventCalendarIds: Set<Long>?
        get() = if (prefs.contains(KEY_EVENT_CALS)) readSet(KEY_EVENT_CALS).mapNotNull { it.toLongOrNull() }.toSet() else null

    fun setLastEventCalendarIds(ids: Set<Long>) {
        prefs.edit().putStringSet(KEY_EVENT_CALS, ids.map { it.toString() }.toSet()).apply()
    }

    /** Última vista elegida en la agenda («DAY», «WEEK», «MONTH», «YEAR»); null = nunca se ha elegido. */
    val agendaModeName: String? get() = prefs.getString(KEY_AGENDA_MODE, null)

    /** Si la vista Mes se muestra en detalle (cada día con sus eventos); se recuerda entre visitas. */
    val agendaDetail: Boolean get() = prefs.getBoolean("agenda_detail", false)

    fun setAgendaDetail(value: Boolean) {
        prefs.edit().putBoolean("agenda_detail", value).apply()
    }

    fun setAgendaModeName(name: String) {
        prefs.edit().putString(KEY_AGENDA_MODE, name).apply()
    }

    /**
     * Eventos importados que el usuario borró en WakeAgenda (clave «cal:…» → cuándo). La sincronización no los vuelve
     * a traer aunque sigan en el calendario del móvil. Se olvidan al año: ya habrán salido de la ventana importada.
     */
    val dismissedImports: Set<String>
        get() {
            val limit = System.currentTimeMillis() - 400L * 24 * 60 * 60 * 1000
            return readSet(KEY_DISMISSED).mapNotNull { entry ->
                val at = entry.substringAfterLast('|', "").toLongOrNull() ?: return@mapNotNull null
                if (at >= limit) entry.substringBeforeLast('|') else null
            }.toSet()
        }

    fun dismissImport(externalId: String) {
        val kept = readSet(KEY_DISMISSED).filterNot { it.substringBeforeLast('|') == externalId }
        prefs.edit().putStringSet(KEY_DISMISSED, (kept + "$externalId|${System.currentTimeMillis()}").toSet()).apply()
    }

    fun markCalendarSynced(atMillis: Long) {
        prefs.edit().putLong(KEY_CAL_LAST_AT, atMillis).apply()
    }

    // Se copia: el conjunto que devuelve SharedPreferences no se debe modificar.
    private fun readSet(key: String): Set<String> = prefs.getStringSet(key, emptySet())?.toSet().orEmpty()

    private fun readHomePlace(): HomePlace? {
        val name = prefs.getString(KEY_HOME_NAME, null) ?: return null
        val lat = prefs.getString(KEY_HOME_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_HOME_LON, null)?.toDoubleOrNull() ?: return null
        return HomePlace(name, lat, lon, prefs.getString(KEY_HOME_COUNTRY, "").orEmpty())
    }

    private companion object {
        const val KEY_NAME = "user_name"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_MORNING_VOICE = "morning_voice"
        const val KEY_WATCH_ALERTS = "watch_alerts"
        const val KEY_THEME = "theme_mode"
        const val KEY_AVATAR = "avatar"
        const val KEY_HOME_NAME = "home_name"
        const val KEY_HOME_LAT = "home_lat"
        const val KEY_HOME_LON = "home_lon"
        const val KEY_HOME_COUNTRY = "home_country"
        const val KEY_HOME_MANUAL = "home_manual"
        const val KEY_HOME_AUTO_AT = "home_auto_at"
        const val KEY_LOCATION_ASKED = "location_asked"
        const val KEY_FAV_TV = "favorite_tv"
        const val KEY_FAV_RADIO = "favorite_radio"
        const val KEY_LAST_RADIO = "last_radio"
        const val KEY_CAL_IDS = "calendar_sync_ids"
        const val KEY_DISMISSED = "calendar_dismissed_imports"
        const val KEY_EVENT_CALS = "event_calendar_ids"
        const val KEY_AGENDA_MODE = "agenda_mode"
        const val KEY_CAL_AUTO = "calendar_auto_sync"
        const val KEY_CAL_LAST_AT = "calendar_last_sync_at"
    }
}
