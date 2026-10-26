package com.wakeagenda.app.domain.model

import java.time.ZoneId

/** Lista de todos los eventos ordenada por fecha, con filtro opcional por categoría. */
object EventListing {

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
    ): List<Event> = events
        .asSequence()
        .filter { category == null || it.category == category }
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
