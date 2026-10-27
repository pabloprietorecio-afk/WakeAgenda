package com.wakeagenda.app.agenda

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Petición de abrir la app en el detalle de un evento (al tocar «Ver» en su aviso): par (id del evento, inicio de la
 * ocurrencia). La pantalla principal la atiende y la borra.
 */
object PendingEventOpen {
    private val _request = MutableStateFlow<Pair<Long, Long>?>(null)
    val request: StateFlow<Pair<Long, Long>?> = _request.asStateFlow()

    fun set(eventId: Long, occurrenceMillis: Long) {
        if (eventId >= 0) _request.value = eventId to occurrenceMillis
    }

    fun clear() { _request.value = null }
}
