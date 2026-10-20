package com.wakeagenda.app.data.prefs

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Preferencias locales sencillas del usuario (de momento, solo su nombre para el saludo). */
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

    private companion object {
        const val KEY_NAME = "user_name"
    }
}
