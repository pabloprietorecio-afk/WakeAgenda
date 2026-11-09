package com.wakeagenda.app.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Idiomas que ofrece la app. [nativeName] es cómo se escribe cada idioma en su propio idioma, para que
 * quien no entienda el actual encuentre el suyo en cualquier selector.
 */
enum class AppLanguage(val tag: String, val locale: Locale, val nativeName: String) {
    ES("es", Locale.forLanguageTag("es-ES"), "Español"),
    EN("en", Locale.forLanguageTag("en-GB"), "English"),
    FR("fr", Locale.forLanguageTag("fr-FR"), "Français"),
    DE("de", Locale.forLanguageTag("de-DE"), "Deutsch"),
    IT("it", Locale.forLanguageTag("it-IT"), "Italiano"),
    JA("ja", Locale.forLanguageTag("ja-JP"), "日本語"),
    ;

    companion object {
        /** Idioma de la app que corresponde al código de un idioma del sistema («fr», «de»...), o null si no se ofrece. */
        fun fromSystemCode(code: String?): AppLanguage? = entries.firstOrNull { it.tag == code }
    }
}

/**
 * Idioma de la interfaz, elegido dentro de la app.
 *
 * - Se guarda en las mismas preferencias que el resto (`wakeagenda_prefs`, clave `language`).
 * - Si el usuario no ha elegido, se usa el idioma del móvil si la app lo ofrece (español, inglés, francés,
 *   alemán, italiano o japonés) y, en cualquier otro caso, inglés.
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
        return AppLanguage.fromSystemCode(device.language) ?: AppLanguage.EN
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
 * Texto en el idioma de la app: `tr("Hola", "Hello", "Bonjour", "Hallo", "Ciao", "こんにちは")`. Cada frase lleva sus seis
 * idiomas juntos (español, inglés, francés, alemán, italiano, japonés), y admite plantillas de Kotlin («$nombre»)
 * en todos ellos. Los seis son obligatorios: así nunca queda un texto sin traducir.
 */
fun tr(es: String, en: String, fr: String, de: String, ita: String, ja: String): String = when (LanguageManager.currentOrDefault()) {
    AppLanguage.ES -> es
    AppLanguage.EN -> en
    AppLanguage.FR -> fr
    AppLanguage.DE -> de
    AppLanguage.IT -> ita
    AppLanguage.JA -> ja
}
