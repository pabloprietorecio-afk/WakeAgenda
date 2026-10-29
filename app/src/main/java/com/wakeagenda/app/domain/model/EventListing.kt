package com.wakeagenda.app.domain.model

import java.text.Normalizer
import java.time.ZoneId

/** Lista de todos los eventos ordenada por fecha, con filtro opcional por categoría. */
object EventListing {

    private fun normalized(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /**
     * Si [event] coincide con la búsqueda [query]: sin distinguir mayúsculas ni tildes, y todas las palabras escritas
     * tienen que aparecer en el título, el lugar, las notas o la categoría. Una búsqueda en blanco coincide con todo.
     */
    fun matches(event: Event, query: String): Boolean {
        val words = normalized(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val haystack = normalized("${event.title} ${event.location} ${event.description} ${event.category.label}")
        return words.all { it in haystack }
    }

    /**
     * Cada evento suelto sale una vez (los pasados solo con [includePast]); cada serie sale una vez, en su próxima
     * ocurrencia (si ya acabó, en la última fecha en que ocurrió solo con [includePast]). Orden: por inicio.
     */
    fun build(
        events: List<Event>,
        nowMillis: Long,
        zone: ZoneId,
        category: EventCategory? = null,
        includePast: Boolean = false,
        query: String = "",
    ): List<Event> = events
        .asSequence()
        .filter { category == null || it.category == category }
        .filter { matches(it, query) }
        .mapNotNull { event ->
            if (event.repeat == EventRepeat.NONE) {
                event.takeIf { includePast || it.endTimeMillis >= nowMillis }
            } else {
                Recurrence.nextOccurrence(event, nowMillis, zone) ?: event.takeIf { includePast }
            }
        }
        .sortedBy { it.startMillis }
        .toList()
}
