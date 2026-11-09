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

    /**
     * Emisora que el coche ofrece sin elegir (tarjeta de la derecha y botón ▶ sin nada puesto): la última que sonó,
     * si no la primera favorita y si no la primera de tu país. Siempre una permitida; null si no hay ninguna.
     */
    fun resumeStation(
        last: RadioStation?,
        favorites: List<RadioStation>,
        country: List<RadioStation>,
        premium: Boolean,
    ): RadioStation? = (listOfNotNull(last) + favorites + country).firstOrNull { isAllowed(it, premium) }

    /**
     * Carpetas de la raíz (pestañas en el coche). «Favoritas» solo si hay alguna, para no abrir una pestaña vacía;
     * si no quedara ninguna carpeta, se deja igualmente para que el coche no muestre una pantalla vacía.
     */
    fun rootFolders(hasFavorites: Boolean, hasCountry: Boolean, premium: Boolean): List<String> {
        val folders = buildList {
            if (hasFavorites) add(FAVORITES_ID)
            if (hasCountry) add(COUNTRY_ID)
            if (premium) add(INTERNATIONAL_ID)
        }
        return folders.ifEmpty { listOf(FAVORITES_ID) }
    }
}
