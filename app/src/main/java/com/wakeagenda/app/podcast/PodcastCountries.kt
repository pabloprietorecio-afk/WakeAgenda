package com.wakeagenda.app.podcast

import java.util.Locale

/**
 * Países de los pódcasts destacados (las tiendas de Apple Podcasts que publican ranking), agrupados por zona. Es
 * independiente del idioma de la app: con la app en español se pueden ver los más escuchados de Italia o Alemania.
 * Lógica pura (sin Android), probada en PodcastCountriesTest.
 */
object PodcastCountries {

    enum class Region { Europe, America, AsiaPacific, AfricaMiddleEast }

    val byRegion: Map<Region, List<String>> = linkedMapOf(
        Region.Europe to listOf(
            "es", "pt", "fr", "it", "de", "at", "ch", "be", "nl", "lu", "ie", "gb", "dk", "se", "no", "fi",
            "pl", "cz", "sk", "hu", "ro", "bg", "gr", "hr", "si", "ee", "lv", "lt", "ua", "tr", "cy", "mt",
        ),
        Region.America to listOf(
            "us", "ca", "mx", "gt", "sv", "hn", "ni", "cr", "pa", "do", "co", "ve", "ec", "pe", "bo", "cl", "ar",
            "uy", "py", "br",
        ),
        Region.AsiaPacific to listOf("jp", "kr", "tw", "hk", "in", "id", "ph", "th", "vn", "my", "sg", "au", "nz"),
        Region.AfricaMiddleEast to listOf("ma", "eg", "za", "ng", "ke", "il", "ae", "sa"),
    )

    val all: List<String> = byRegion.values.flatten()

    /** Los que salen siempre a mano, en la fila de banderas (después del país de casa). */
    private val QUICK = listOf("es", "it", "de", "fr", "pt", "gb", "us", "mx", "ar", "jp")

    /**
     * Fila de banderas: primero [home] (el país de la app), luego los habituales; si [selected] es otro (elegido en
     * «Todos los países»), entra el segundo para que se vea marcado sin que la fila salte.
     */
    fun quickList(home: String, selected: String): List<String> {
        val base = (listOf(home.lowercase()) + QUICK).distinct()
        val sel = selected.lowercase()
        return if (sel in base) base else base.take(1) + sel + base.drop(1)
    }

    fun isKnown(code: String?): Boolean = code != null && code.lowercase() in all

    /** 🇪🇸 a partir de «es» (dos letras regionales). Si el código no son dos letras, 🌍. */
    fun flag(code: String): String {
        val c = code.uppercase()
        if (c.length != 2 || !c.all { it in 'A'..'Z' }) return "🌍"
        val first = Character.toChars(0x1F1E6 + (c[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (c[1] - 'A'))
        return String(first) + String(second)
    }

    /** Nombre del país en el idioma [locale] («Italia», «Italy», «イタリア»…). */
    fun name(code: String, locale: Locale): String =
        Locale("", code.uppercase()).getDisplayCountry(locale).ifBlank { code.uppercase() }
}
