package com.wakeagenda.app.ads

/** Decide cada cuánto sale el banner de Inicio: como mucho una vez cada [INTERVAL_MS] mientras la app está abierta. */
object HomeAdGate {
    private const val INTERVAL_MS = 20 * 60_000L
    private var lastShown = 0L

    @Synchronized
    fun claim(now: Long = System.currentTimeMillis()): Boolean {
        if (lastShown != 0L && now - lastShown < INTERVAL_MS) return false
        lastShown = now
        return true
    }
}
