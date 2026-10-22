package com.wakeagenda.app.data.prefs

import android.content.Context
import com.wakeagenda.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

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

    /** Voz del resumen de la mañana y lectura de noticias; se recuerda entre alarmas. */
    private val _morningVoice = MutableStateFlow(prefs.getBoolean(KEY_MORNING_VOICE, true))
    val morningVoice: StateFlow<Boolean> = _morningVoice.asStateFlow()

    fun setMorningVoice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MORNING_VOICE, enabled).apply()
        _morningVoice.value = enabled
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

    fun setHomePlace(place: HomePlace?) {
        prefs.edit().apply {
            if (place == null) {
                remove(KEY_HOME_NAME).remove(KEY_HOME_LAT).remove(KEY_HOME_LON).remove(KEY_HOME_COUNTRY)
            } else {
                putString(KEY_HOME_NAME, place.name)
                putString(KEY_HOME_LAT, place.latitude.toString())
                putString(KEY_HOME_LON, place.longitude.toString())
                putString(KEY_HOME_COUNTRY, place.countryCode)
            }
        }.apply()
        _homePlace.value = place
    }

    private fun readHomePlace(): HomePlace? {
        val name = prefs.getString(KEY_HOME_NAME, null) ?: return null
        val lat = prefs.getString(KEY_HOME_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_HOME_LON, null)?.toDoubleOrNull() ?: return null
        return HomePlace(name, lat, lon, prefs.getString(KEY_HOME_COUNTRY, "").orEmpty())
    }

    private companion object {
        const val KEY_NAME = "user_name"
        const val KEY_MORNING_VOICE = "morning_voice"
        const val KEY_THEME = "theme_mode"
        const val KEY_AVATAR = "avatar"
        const val KEY_HOME_NAME = "home_name"
        const val KEY_HOME_LAT = "home_lat"
        const val KEY_HOME_LON = "home_lon"
        const val KEY_HOME_COUNTRY = "home_country"
    }
}
