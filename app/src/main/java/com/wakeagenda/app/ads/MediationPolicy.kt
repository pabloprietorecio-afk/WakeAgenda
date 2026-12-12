package com.wakeagenda.app.ads

internal object MediationPolicy {
    fun fresh(ageMs: Long) = ageMs in 0L until 60 * 60 * 1000L

    // Solo se cambia de tamaño en el siguiente reintento programado.
    fun fallbackWidth(widthDp: Int, failures: Int): Int? = when {
        failures % 2 != 1 -> null
        widthDp >= 728 -> 728
        widthDp >= 320 -> 320
        else -> null
    }

    fun retryMs(failures: Int) = (30_000L shl (failures - 1).coerceIn(0, 4)).coerceAtMost(300_000L)
}
