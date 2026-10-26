package com.wakeagenda.app.alarm

import android.content.Context

/**
 * Tope de insistencia de la alarma: contado desde la primera vez que suena (no desde cada suspensión), pasado ese
 * tiempo la alarma se rinde y deja un aviso en lugar de volver a sonar indefinidamente.
 */
object RingLimit {
    /** Opciones en minutos; 0 = sin límite. */
    val OPTIONS = listOf(15, 30, 60, 0)
    const val DEFAULT_MINUTES = 30

    private const val PREFS = "wakeagenda_prefs"
    private const val KEY_MAX = "ring_limit_minutes"
    private const val KEY_EPISODE_ID = "ring_episode_alarm_id"
    private const val KEY_EPISODE_START = "ring_episode_start"

    /**
     * ¿Hay que rendirse en vez de suspender? Sí si la próxima vez que sonaría (ahora + [snoozeMinutes]) cae pasado
     * el tope. [capMinutes] 0 = nunca. El tope efectivo nunca es menor que dos suspensiones: con una suspensión larga
     * (hasta 30 min) y un tope corto la alarma no puede quedarse sin poder suspenderse ni una vez.
     */
    fun shouldGiveUp(episodeStartMillis: Long, nowMillis: Long, snoozeMinutes: Int, capMinutes: Int): Boolean {
        if (capMinutes <= 0 || episodeStartMillis <= 0L) return false
        val effectiveCap = maxOf(capMinutes, 2 * snoozeMinutes)
        return nowMillis + snoozeMinutes * 60_000L - episodeStartMillis > effectiveCap * 60_000L
    }

    /** Siguiente opción al pulsar el ajuste (15 → 30 → 60 → sin límite → 15). */
    fun next(current: Int): Int = OPTIONS[(OPTIONS.indexOf(current).takeIf { it >= 0 }?.plus(1) ?: 0) % OPTIONS.size]

    fun maxMinutes(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_MAX, DEFAULT_MINUTES)

    fun setMaxMinutes(context: Context, minutes: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_MAX, minutes).apply()
    }

    /** Marca el inicio de la insistencia: al sonar de nuevo tras una suspensión de la misma alarma se conserva; si no, empieza ahora. */
    fun onRingStarted(context: Context, alarmId: Long, isSnooze: Boolean, nowMillis: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sameEpisode = isSnooze && prefs.getLong(KEY_EPISODE_ID, -1L) == alarmId && prefs.getLong(KEY_EPISODE_START, 0L) > 0L
        if (!sameEpisode) prefs.edit().putLong(KEY_EPISODE_ID, alarmId).putLong(KEY_EPISODE_START, nowMillis).apply()
    }

    fun episodeStart(context: Context, alarmId: Long): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (prefs.getLong(KEY_EPISODE_ID, -1L) == alarmId) prefs.getLong(KEY_EPISODE_START, 0L) else 0L
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_EPISODE_ID).remove(KEY_EPISODE_START).apply()
    }
}
