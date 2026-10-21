package com.wakeagenda.app.ui.alarms

/**
 * Interpreta lo que el usuario escribe en los campos de hora y minutos del editor de alarmas.
 * Devuelve (hora, minuto) o null si no es una hora válida. Un campo de minutos vacío cuenta como 00.
 */
fun parseTimeInput(hours: String, minutes: String): Pair<Int, Int>? {
    val h = hours.trim().toIntOrNull() ?: return null
    val m = minutes.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
    return if (h in 0..23 && m in 0..59) h to m else null
}
