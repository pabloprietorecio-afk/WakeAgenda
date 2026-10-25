package com.wakeagenda.app.ui.components

import kotlin.math.roundToInt

/**
 * Geometría (pura y comprobable) de la esfera del reloj para elegir la hora.
 *
 * Los ángulos van en grados, en el sentido de las agujas del reloj y desde las 12 (arriba = 0°).
 * Las horas, en formato 24 h, usan dos anillos como el reloj de Android: el exterior para 12, 1…11 y el interior
 * para 00, 13…23. Los minutos usan un solo anillo.
 */
object ClockMath {
    /** Por debajo de esta fracción del radio de la esfera se toca el anillo interior de las horas. */
    const val INNER_RING_THRESHOLD = 0.65

    fun hourAt(angleDeg: Double, radiusFraction: Double): Int {
        val slot = (angleDeg / 30.0).roundToInt().mod(12)
        val inner = radiusFraction < INNER_RING_THRESHOLD
        return if (!inner) (if (slot == 0) 12 else slot) else (if (slot == 0) 0 else 12 + slot)
    }

    fun minuteAt(angleDeg: Double): Int = (angleDeg / 6.0).roundToInt().mod(60)

    fun angleOfHour(hour: Int): Double = (hour.mod(12)) * 30.0

    fun angleOfMinute(minute: Int): Double = minute.mod(60) * 6.0

    /** 00 y 13…23 están en el anillo interior; 1…12 en el exterior. */
    fun isInnerRing(hour: Int): Boolean = hour == 0 || hour > 12

    /** Ángulo (0° = arriba, horario) de un toque a [dx], [dy] del centro (la y de pantalla crece hacia abajo). */
    fun angleOf(dx: Double, dy: Double): Double = (Math.toDegrees(Math.atan2(dx, -dy)) + 360.0) % 360.0
}
