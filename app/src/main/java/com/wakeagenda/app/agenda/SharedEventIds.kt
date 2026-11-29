package com.wakeagenda.app.agenda

import android.content.Context
import java.util.UUID

/**
 * Identificadores de los eventos compartidos por enlace, para poder mandar actualizaciones.
 *
 * Cada evento que se comparte recibe un identificador fijo ([uidFor]) que va dentro del enlace. Quien lo recibe guarda
 * qué evento suyo corresponde a ese identificador ([remember]); si después le llega otro enlace con el mismo, se abre
 * ese evento con los cambios en vez de crear un duplicado. Quien reenvía un evento recibido mantiene el mismo
 * identificador, así que las actualizaciones del original llegan a todos.
 *
 * Solo vive en el móvil (sin servidor). Se guarda aparte de la base de datos, así que no afecta a la sincronización
 * con los calendarios del móvil.
 */
object SharedEventIds {
    private const val PREFS = "wakeagenda_shared_events"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Identificador del evento [eventId] para compartirlo (se crea la primera vez y ya no cambia). */
    fun uidFor(context: Context, eventId: Long): String {
        val p = prefs(context)
        p.getString("eid:$eventId", null)?.let { return it }
        val uid = UUID.randomUUID().toString().replace("-", "").take(20)
        p.edit().putString("eid:$eventId", uid).putLong("uid:$uid", eventId).apply()
        return uid
    }

    /** ¿Ya se había compartido antes? (entonces el nuevo enlace es una actualización). */
    fun wasShared(context: Context, eventId: Long): Boolean = prefs(context).getBoolean("sent:$eventId", false)

    fun markShared(context: Context, eventId: Long) {
        prefs(context).edit().putBoolean("sent:$eventId", true).apply()
    }

    /** El evento de este móvil que corresponde al compartido [uid], o null si no se tiene. */
    fun localIdFor(context: Context, uid: String): Long? =
        prefs(context).getLong("uid:$uid", -1L).takeIf { it > 0 }

    /** Tras guardar un evento recibido: [uid] es ahora el evento [eventId] de este móvil. */
    fun remember(context: Context, uid: String, eventId: Long) {
        if (uid.isBlank() || eventId <= 0) return
        prefs(context).edit().putLong("uid:$uid", eventId).putString("eid:$eventId", uid).apply()
    }
}
