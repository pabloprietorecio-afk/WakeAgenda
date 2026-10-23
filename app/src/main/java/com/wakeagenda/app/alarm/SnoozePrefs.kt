package com.wakeagenda.app.alarm

import android.content.Context

/** Minutos de suspensión elegidos con las flechas de la pantalla de la alarma (3 por defecto, de 1 a 30). */
object SnoozePrefs {
    const val MIN = 1
    const val MAX = 30
    private const val KEY = "snooze_minutes"

    fun clamp(minutes: Int): Int = minutes.coerceIn(MIN, MAX)

    fun get(context: Context): Int =
        clamp(context.getSharedPreferences("wakeagenda_prefs", Context.MODE_PRIVATE).getInt(KEY, AlarmConstants.SNOOZE_MINUTES))

    fun set(context: Context, minutes: Int) {
        context.getSharedPreferences("wakeagenda_prefs", Context.MODE_PRIVATE).edit().putInt(KEY, clamp(minutes)).apply()
    }
}
