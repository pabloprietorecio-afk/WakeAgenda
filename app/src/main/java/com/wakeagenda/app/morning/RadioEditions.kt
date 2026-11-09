package com.wakeagenda.app.morning

import android.content.Context
import com.wakeagenda.app.i18n.tr

/** Cadenas españolas con desconexiones locales (programación propia en cada ciudad o comunidad). */
enum class RadioBrand(
    /** Nombre de la emisora en la lista de la app («Cadena SER»…). */
    val stationName: String,
    /** Cómo se llama cada edición en el directorio («SER Córdoba», «Radio Nacional Andalucía»…). */
    val prefix: String,
) {
    SER("Cadena SER", "SER"),
    COPE("COPE", "COPE"),
    ONDA_CERO("Onda Cero", "Onda Cero"),
    RNE("Radio Nacional (RNE)", "Radio Nacional"),
    ESRADIO("esRadio", "esRadio"),
}

/** Una edición local: su nombre («Córdoba»), la comunidad a la que pertenece y sus emisiones https. */
data class RadioEdition(val name: String, val region: String, val streams: List<String>)

/**
 * Ediciones locales de una misma emisora (p. ej. la SER de Madrid y la de Córdoba emiten informativos y programas
 * locales distintos). La elegida se recuerda por emisora y se usa siempre que suene esa emisora: desde Inicio, desde
 * Ocio y en el resumen de la mañana tras la alarma.
 */
object RadioEditions {
    private const val PREFS = "wakeagenda_prefs"
    private fun key(brand: RadioBrand) = "radio_edition_${brand.name}"

    /** La cadena a la que pertenece [station], si tiene ediciones locales. */
    fun brandOf(station: RadioStation): RadioBrand? =
        if (station.country != "ES") null else RadioBrand.entries.firstOrNull { it.stationName == station.name }

    fun editionsOf(station: RadioStation): List<RadioEdition> = brandOf(station)?.let(RadioEditionsData::forBrand).orEmpty()

    /** Edición elegida para [station]; null = la nacional (la de siempre). */
    fun chosen(context: Context, station: RadioStation): RadioEdition? {
        val brand = brandOf(station) ?: return null
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(brand), null) ?: return null
        return RadioEditionsData.forBrand(brand).firstOrNull { it.name == name }
    }

    /** Guarda la edición de [station] (null = volver a la nacional). */
    fun choose(context: Context, station: RadioStation, edition: RadioEdition?) {
        val brand = brandOf(station) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (edition == null) remove(key(brand)) else putString(key(brand), edition.name)
        }.apply()
    }

    /**
     * La emisora tal como debe sonar: con la edición elegida, su nombre pasa a «Cadena SER · Córdoba» y se usan solo
     * las emisiones de esa edición (no se busca en el directorio, que podría devolver otra ciudad o la nacional).
     */
    fun resolve(station: RadioStation, edition: RadioEdition?): RadioStation =
        if (edition == null || brandOf(station) == null) station
        else station.copy(
            name = displayName(station, edition),
            search = "${brandOf(station)!!.prefix} ${edition.name}",
            streams = edition.streams,
            directory = false,
        )

    fun displayName(station: RadioStation, edition: RadioEdition?): String =
        if (edition == null) station.name else "${station.name} · ${edition.name}"

    /** Etiqueta del botón de edición: «Nacional» o el nombre de la local. */
    fun label(edition: RadioEdition?): String =
        edition?.name ?: tr("Nacional", "National", "Nationale", "National", "Nazionale", "全国")

    private fun norm(text: String): String =
        java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase(java.util.Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /**
     * Ediciones cuyo nombre coincide con tu ciudad («Córdoba» para Córdoba; «Madrid», «Madrid Norte»… para Madrid).
     * Es solo por nombre: si vives en un pueblo sin edición propia no sale ninguna y se puede buscar a mano.
     */
    fun nearby(editions: List<RadioEdition>, homeName: String?): List<RadioEdition> {
        val home = norm(homeName.orEmpty().substringBefore(','))
        if (home.length < 3) return emptyList()
        return editions.filter { e ->
            val n = norm(e.name)
            n == home || n.startsWith("$home ") || home.startsWith("$n ") || n.split(' ').contains(home)
        }
    }

    /** Filtro del buscador de ediciones: por nombre o por comunidad, sin tildes. */
    fun matches(edition: RadioEdition, query: String): Boolean {
        val q = norm(query)
        return q.isEmpty() || norm(edition.name).contains(q) || norm(edition.region).contains(q)
    }
}
