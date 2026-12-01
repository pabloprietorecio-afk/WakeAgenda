package com.wakeagenda.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.wakeagenda.app.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Un temporizador en curso: su [id] y, o bien el instante [endAt] en que sonará (en marcha) o bien los
 * [remainingMs] restantes (pausado).
 */
data class RunningTimer(
    val id: Long,
    val endAt: Long? = null,
    val remainingMs: Long? = null,
    val label: String = "",
    /**
     * `true` si es un aviso a una hora concreta («avísame mañana a las 8:30…», creado por voz o por el asistente IA):
     * no se enseña como cuenta atrás en Inicio ni en Alarmas, sino como tarjeta en «Pendientes».
     */
    val reminder: Boolean = false,
) {
    /** `true` cuando la cuenta atrás está pausada (sin instante de fin, solo ms restantes guardados). */
    val paused: Boolean get() = endAt == null
}

/**
 * Temporizadores: una o varias cuentas atrás que NO crean ninguna alarma. Se guardan en preferencias (sobreviven
 * al cierre de la app) y cada una programa su aviso exacto por el mismo camino que una alarma
 * (AlarmReceiver → AlarmService): mismo sonido, reto de preguntas, suspensión y notificación, con el nombre
 * «Temporizador». Cada timer tiene su propio aviso e identificador, así pueden ir varios a la vez y el usuario
 * puede pausar, reanudar o eliminar cada uno.
 */
@Singleton
class TimerManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    private val _timers = MutableStateFlow(load())
    /** Todos los temporizadores (en marcha y pausados). */
    val timers: StateFlow<List<RunningTimer>> = _timers.asStateFlow()

    private val _countdowns = MutableStateFlow(_timers.value.filterNot { it.reminder })
    /** Solo las cuentas atrás de verdad (sin los avisos a una hora concreta, que van a «Pendientes»). */
    val countdowns: StateFlow<List<RunningTimer>> = _countdowns.asStateFlow()

    /** Arranca un temporizador de [minutes] minutos y devuelve su id. */
    fun start(minutes: Int, label: String = ""): Long = startAt(System.currentTimeMillis() + minutes * 60_000L, label)

    /**
     * Arranca un temporizador que suena en el instante [endAt] (milisegundos) con el texto [label] (vacío = «Temporizador»).
     * Lo usan los avisos por voz: «avísame a las 18:30 llamar a mamá».
     */
    fun startAt(endAt: Long, label: String = "", reminder: Boolean = false): Long {
        val id = prefs.getLong(KEY_NEXT_ID, 1L)
        // El texto se guarda aparte: al sonar, la cuenta atrás ya se ha borrado de la lista ([onFired]).
        prefs.edit()
            .putLong(KEY_NEXT_ID, id + 1)
            .putString(labelKey(id), label.trim())
            .remove(labelKey(id - LABELS_KEPT))
            .apply()
        val list = _timers.value + RunningTimer(id, endAt = endAt, label = label.trim(), reminder = reminder)
        save(list)
        publish(list)
        schedule(id, endAt)
        return id
    }

    /** Texto con el que suena el temporizador de la alarma [alarmId]: el dictado o «Temporizador». */
    fun titleOf(alarmId: Long): String = titleOf(context, alarmId)

    /** Pausa un temporizador en marcha: cancela su aviso y guarda los milisegundos restantes. */
    fun pause(id: Long) {
        val t = _timers.value.find { it.id == id } ?: return
        val end = t.endAt ?: return
        val remaining = (end - System.currentTimeMillis()).coerceAtLeast(0L)
        alarmManager.cancel(fire(id))
        replace(id) { it.copy(endAt = null, remainingMs = remaining) }
    }

    /** Reanuda un temporizador pausado: programa su aviso con los milisegundos que faltaban. */
    fun resume(id: Long) {
        val t = _timers.value.find { it.id == id } ?: return
        val remaining = t.remainingMs ?: return
        val end = System.currentTimeMillis() + remaining
        replace(id) { it.copy(endAt = end, remainingMs = null) }
        schedule(id, end)
    }

    /** Elimina un temporizador (en marcha o pausado) y, si estaba en marcha, cancela su aviso. */
    fun remove(id: Long) {
        val t = _timers.value.find { it.id == id } ?: return
        if (!t.paused) alarmManager.cancel(fire(id))
        replace(id) { null }
    }

    /** El temporizador [id] ya ha sonado: desaparece. */
    fun onFired(id: Long) {
        replace(id) { null }
    }

    /** Tras reiniciar el móvil hay que volver a programar los avisos. Devuelve si había alguno pendiente. */
    fun restore(): Boolean {
        val now = System.currentTimeMillis()
        var any = false
        val list = _timers.value.filter { t ->
            if (t.paused) return@filter true
            val still = t.endAt!! > now
            if (still) {
                schedule(t.id, t.endAt!!)
                any = true
            }
            still
        }
        if (list.size != _timers.value.size) save(list)
        publish(list)
        return any
    }

    // ---- Internos ----

    /** Aplica [transform] al timer [id] (si devuelve null, se elimina) y persiste. */
    private fun replace(id: Long, transform: (RunningTimer) -> RunningTimer?) {
        val list = _timers.value.mapNotNull { if (it.id == id) transform(it) else it }
        save(list)
        publish(list)
    }

    /** Actualiza las dos listas y, si hay avisos de por medio, la pantalla «Pendientes» y el numerito del botón lila. */
    private fun publish(list: List<RunningTimer>) {
        val touchedReminders = list.any { it.reminder } || _timers.value.any { it.reminder }
        _timers.value = list
        _countdowns.value = list.filterNot { it.reminder }
        if (touchedReminders) com.wakeagenda.app.assistant.PendingRequests.touch()
    }

    private fun load(): List<RunningTimer> {
        val raw = prefs.getString(KEY_LIST, null)
        if (raw != null) return parse(raw)
        // Primera vez con la versión nueva: antes solo existía un temporizador, sin id, en la clave antigua.
        val legacyEnd = prefs.getLong(KEY_END_LEGACY, 0L)
        prefs.edit().remove(KEY_END_LEGACY).apply()
        if (legacyEnd <= System.currentTimeMillis()) return emptyList()
        // Se reprograma el aviso con el id nuevo (1): el código del PendingIntent es distinto.
        alarmManager.cancel(legacyFire())
        if (prefs.getLong(KEY_NEXT_ID, 1L) < 2L) prefs.edit().putLong(KEY_NEXT_ID, 2L).apply()
        val list = listOf(RunningTimer(1L, endAt = legacyEnd))
        save(list)
        schedule(1L, legacyEnd)
        return list
    }

    private fun save(list: List<RunningTimer>) {
        val arr = JSONArray()
        list.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id)
            o.put("endAt", t.endAt ?: JSONObject.NULL)
            o.put("remainingMs", t.remainingMs ?: JSONObject.NULL)
            o.put("label", t.label)
            o.put("reminder", t.reminder)
            arr.put(o)
        }
        prefs.edit().putString(KEY_LIST, arr.toString()).apply()
    }

    private fun schedule(id: Long, end: Long) {
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(end, openApp()), fire(id))
        } catch (e: SecurityException) {
            Log.e(TAG, "Sin permiso de alarma exacta; se usa un aviso aproximado (timer ${id})", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, fire(id))
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Mismo aviso que usa una alarma normal (AlarmReceiver), con el identificador de este timer concreto. */
    private fun fire(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, (AlarmConstants.timerAlarmId(id) * 2).toInt(),
        Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmConstants.ACTION_FIRE)
            .putExtra(AlarmConstants.EXTRA_ALARM_ID, AlarmConstants.timerAlarmId(id))
            .putExtra(AlarmConstants.EXTRA_IS_SNOOZE, false),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Aviso del temporizador antiguo (sin id): se cancela al migrar a la versión nueva. */
    private fun legacyFire(): PendingIntent = PendingIntent.getBroadcast(
        context, (AlarmConstants.TIMER_ALARM_ID * 2).toInt(),
        Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmConstants.ACTION_FIRE)
            .putExtra(AlarmConstants.EXTRA_ALARM_ID, AlarmConstants.TIMER_ALARM_ID)
            .putExtra(AlarmConstants.EXTRA_IS_SNOOZE, false),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Acceso al temporizador único de la app desde código sin Hilt (la pantalla «Pendientes»). */
    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface Access {
        fun timerManager(): TimerManager
    }

    companion object {
        private const val TAG = "TimerManager"

        fun get(context: Context): TimerManager =
            dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).timerManager()

        /** Avisos a una hora concreta todavía por sonar, leídos de lo guardado (para «Pendientes»). */
        fun storedReminders(context: Context): List<RunningTimer> =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LIST, null)
                ?.let(::parse).orEmpty()
                .filter { it.reminder && (it.endAt ?: 0L) > System.currentTimeMillis() }

        private fun parse(raw: String): List<RunningTimer> = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val label = o.optString("label", "")
                RunningTimer(
                    id = o.getLong("id"),
                    endAt = if (o.isNull("endAt")) null else o.getLong("endAt"),
                    remainingMs = if (o.isNull("remainingMs")) null else o.getLong("remainingMs"),
                    label = label,
                    // Guardados antes de existir la marca: los que llevan texto venían de un aviso por voz o del asistente.
                    reminder = if (o.has("reminder")) o.getBoolean("reminder") else label.isNotBlank(),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
        private const val PREFS = "wakeagenda_timer"
        private const val KEY_LIST = "timers"
        private const val KEY_NEXT_ID = "next_id"
        private const val KEY_END_LEGACY = "end_at"
        private const val LABELS_KEPT = 50L
        private fun labelKey(id: Long) = "label_$id"
        /** Nombre con el que aparece al sonar. */
        fun title(): String = com.wakeagenda.app.i18n.tr("Temporizador", "Timer", "Minuteur", "Timer", "Timer", "タイマー")

        /** Texto del temporizador de la alarma [alarmId] (lo dictado por voz) o, si no tiene, «Temporizador». */
        fun titleOf(context: Context, alarmId: Long): String =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(labelKey(AlarmConstants.timerIdOf(alarmId)), null)
                ?.takeIf { it.isNotBlank() } ?: title()
    }
}
