package com.wakeagenda.app.morning

/**
 * Lo que la radio muestra en el coche (Android Auto): identificadores del árbol de carpetas y emisoras, y paginado.
 * Lógica pura; los elementos multimedia los construye [PlaybackService].
 *
 * Árbol: raíz → «Favoritas» · «Emisoras de tu país» · «Internacionales» (Premium) → emisoras.
 */
object RadioLibrary {
    const val ROOT_ID = "wakeagenda_root"
    const val FAVORITES_ID = "favorites"
    const val COUNTRY_ID = "country"
    const val INTERNATIONAL_ID = "international"

    private const val STATION_PREFIX = "radio:"

    /** Identificador de una emisora en el árbol («radio:Cadena SER»). */
    fun stationId(station: RadioStation): String = STATION_PREFIX + station.name

    /** Nombre de la emisora de un identificador, o null si no es el de una emisora (una carpeta, p. ej.). */
    fun stationName(mediaId: String): String? =
        if (mediaId.startsWith(STATION_PREFIX)) mediaId.removePrefix(STATION_PREFIX).ifEmpty { null } else null

    /** Página [page] (desde 0) de [pageSize] elementos; sin página válida, la lista entera. */
    fun <T> page(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (page < 0 || pageSize <= 0) return items
        val from = page.toLong() * pageSize
        if (from >= items.size) return emptyList()
        return items.subList(from.toInt(), minOf(items.size.toLong(), from + pageSize).toInt())
    }

    /** Las internacionales y las de otros países del directorio son Premium; las demás, gratis. */
    fun isAllowed(station: RadioStation, premium: Boolean): Boolean = premium || station.country != INTERNATIONAL
}
