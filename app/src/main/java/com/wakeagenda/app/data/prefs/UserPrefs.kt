package com.wakeagenda.app.data.prefs

import android.content.Context
import com.wakeagenda.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Preferencias locales sencillas del usuario: nombre para el saludo y tema. */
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

    private companion object {
        const val KEY_NAME = "user_name"
        const val KEY_THEME = "theme_mode"
    }
}
