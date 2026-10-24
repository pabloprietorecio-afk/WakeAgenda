package com.wakeagenda.app.ui.util

/**
 * Convierte un arrastre vertical continuo en pasos enteros, como una rueda: cada [stepPx] que el dedo sube suma 1 y
 * cada [stepPx] que baja resta 1. Lo que no llega a un paso se guarda para el siguiente movimiento, así que un
 * arrastre lento y uno rápido recorren la misma distancia en total.
 */
class DragSteps(private val stepPx: Float) {
    private var accumulated = 0f

    /** [deltaY] es el movimiento del dedo (negativo = hacia arriba). Devuelve los pasos nuevos (positivo = sumar). */
    fun consume(deltaY: Float): Int {
        if (stepPx <= 0f) return 0
        accumulated += deltaY
        var steps = 0
        while (accumulated <= -stepPx) {
            steps++
            accumulated += stepPx
        }
        while (accumulated >= stepPx) {
            steps--
            accumulated -= stepPx
        }
        return steps
    }

    /** Al empezar o terminar un gesto se descarta el resto que no llegó a ser un paso. */
    fun reset() {
        accumulated = 0f
    }
}
