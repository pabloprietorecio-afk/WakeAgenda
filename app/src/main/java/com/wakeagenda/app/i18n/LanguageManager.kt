package com.wakeagenda.app.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/** Idiomas que ofrece la app. */
enum class AppLanguage(val tag: String, val locale: Locale) {
    ES("es", Locale.forLanguageTag("es-ES")),
    EN("en", Locale.forLanguageTag("en-GB")),
    ;

    /** El otro idioma: el botón de la cabecera alterna entre los dos. */
    fun other(): AppLanguage = if (this == ES) EN else ES
}

/**
 * Idioma de la interfaz, elegido dentro de la app.
 *
 * - Se guarda en las mismas preferencias que el resto (`wakeagenda_prefs`, clave `language`).
 * - Si el usuario no ha elegido, se usa el idioma del móvil: español si es español y, en cualquier
 *   otro caso, inglés.
 * - [wrap] se aplica en `attachBaseContext` de la aplicación y de cada actividad; para textos fuera de
 *   la interfaz (servicios, notificaciones, alarmas) se usa [string] o [Context.localized].
 */
object LanguageManager {
    private const val PREFS = "wakeagenda_prefs"
    private const val KEY = "language"

    @Volatile private var cached: AppLanguage? = null

    /** Idioma activo (el elegido o, si no hay elección, el del móvil). */
    fun current(context: Context): AppLanguage {
        cached?.let { return it }
        // Sin «applicationContext»: en attachBaseContext de la aplicación todavía no existe.
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        val language = AppLanguage.entries.firstOrNull { it.tag == saved } ?: systemDefault()
        cached = language
        return language
    }

    /** Idioma activo sin necesitar un contexto, para código de utilidades (fechas, formatos). */
    fun currentOrDefault(): AppLanguage = cached ?: systemDefault()

    fun set(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, language.tag)
            .apply()
        cached = language
        Locale.setDefault(language.locale)
    }

    /** Contexto con el idioma de la app aplicado. */
    fun wrap(base: Context): Context {
        val language = current(base)
        Locale.setDefault(language.locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(language.locale)
        config.setLocales(LocaleList(language.locale))
        return base.createConfigurationContext(config)
    }

    /** Texto de un recurso en el idioma de la app, también desde servicios y receptores. */
    fun string(context: Context, @StringRes id: Int, vararg args: Any): String =
        wrap(context).resources.getString(id, *args)

    fun plural(context: Context, @PluralsRes id: Int, quantity: Int, vararg args: Any): String =
        wrap(context).resources.getQuantityString(id, quantity, *args)

    private fun systemDefault(): AppLanguage {
        // En pruebas unitarias (JVM sin Android) no hay recursos del sistema: se usa español, el idioma original.
        val device = runCatching { Resources.getSystem().configuration.locales.get(0) }.getOrNull()
            ?: return AppLanguage.ES
        return if (device.language == "es") AppLanguage.ES else AppLanguage.EN
    }

    /** Solo para pruebas: fuerza un idioma (o `null` para volver al del sistema). */
    internal fun overrideForTests(language: AppLanguage?) {
        cached = language
        if (language != null) Locale.setDefault(language.locale)
    }
}

/** Atajo: `context.localized()` devuelve el contexto con el idioma de la app. */
fun Context.localized(): Context = LanguageManager.wrap(this)

/** Locale de la app para fechas, números y mayúsculas. */
fun appLocale(): Locale = LanguageManager.currentOrDefault().locale

/** `true` si la interfaz está en español. */
fun isSpanish(): Boolean = LanguageManager.currentOrDefault() == AppLanguage.ES

/**
 * Texto en el idioma de la app: `tr("Hola", "Hello")`. Cada frase lleva su español y su inglés juntos,
 * y admite plantillas de Kotlin («$nombre») en ambos idiomas.
 */
fun tr(es: String, en: String): String = if (isSpanish()) es else en
