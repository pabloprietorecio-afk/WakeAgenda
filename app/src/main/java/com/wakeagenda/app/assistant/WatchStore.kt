package com.wakeagenda.app.assistant

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Una fecha vigilada: «avísame una semana antes de las elecciones» cuando aún no hay fecha oficial. */
data class Watch(
    val id: Long,
    val topic: String,
    val eventTitle: String,
    val remindBeforeDays: Int,
    val createdAt: Long,
    val lastCheckedAt: Long,
    val lastNote: String,
)

/**
 * Las vigilancias activas (pocas: [MAX_WATCHES] como mucho), guardadas como JSON en las preferencias. No se usa Room
 * para no tocar el esquema de la base de datos de la app por una lista tan corta.
 */
@Singleton
class WatchStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<Watch> {
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                val topic = o.optString("topic")
                if (topic.isBlank()) return@mapNotNull null
                Watch(
                    id = o.optLong("id", 0L),
                    topic = topic,
                    eventTitle = o.optString("eventTitle"),
                    remindBeforeDays = o.optInt("remindBeforeDays", 0),
                    createdAt = o.optLong("createdAt", 0L),
                    lastCheckedAt = o.optLong("lastCheckedAt", 0L),
                    lastNote = o.optString("lastNote"),
                )
            }
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }

    /** `false` si ya hay [MAX_WATCHES] (cada comprobación semanal tiene coste). */
    @Synchronized
    fun add(watch: Watch): Boolean {
        val current = all()
        if (current.size >= MAX_WATCHES) return false
        save(current + watch)
        return true
    }

    @Synchronized
    fun update(watch: Watch) {
        save(all().map { if (it.id == watch.id) watch else it })
    }

    @Synchronized
    fun remove(id: Long) {
        save(all().filter { it.id != id })
    }

    private fun save(list: List<Watch>) {
        val array = JSONArray()
        for (w in list) {
            array.put(
                JSONObject()
                    .put("id", w.id)
                    .put("topic", w.topic)
                    .put("eventTitle", w.eventTitle)
                    .put("remindBeforeDays", w.remindBeforeDays)
                    .put("createdAt", w.createdAt)
                    .put("lastCheckedAt", w.lastCheckedAt)
                    .put("lastNote", w.lastNote),
            )
        }
        prefs.edit().putString(KEY_LIST, array.toString()).apply()
        PendingRequests.touch()
    }

    companion object {
        const val MAX_WATCHES = 5
        private const val PREFS = "wakeagenda_watches"
        private const val KEY_LIST = "list"
    }
}
