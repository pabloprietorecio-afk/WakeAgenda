package com.wakeagenda.app

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Las pantallas de WakeAgenda van siempre en vertical. La única excepción es la TV a pantalla completa, que deja girar
 * el móvil para verla en horizontal mientras está abierta.
 *
 * Las ventanas sueltas (evento, suspender, «Añadir al calendario», error) lo fijan en el manifest. La principal y la de
 * la alarma lo aplican aquí, en tiempo de ejecución, porque desde las dos se puede abrir la TV. El estado vive fuera
 * de la actividad: al girar con la TV abierta, la actividad recreada ya sale permitiendo el giro y no vuelve a vertical.
 *
 * Android 16 ignora el bloqueo de orientación en pantallas grandes (ancho mínimo de 600 dp: tablets, plegables abiertos).
 */
object ScreenRotation {
    private val _allowed = MutableStateFlow(false)
    val allowed: StateFlow<Boolean> = _allowed.asStateFlow()

    fun allow(value: Boolean) {
        _allowed.value = value
    }

    /** Aplica la orientación a [activity] mientras viva: vertical, o la del usuario si la TV está abierta. */
    fun follow(activity: ComponentActivity) {
        activity.lifecycleScope.launch {
            allowed.collect { allowed ->
                activity.requestedOrientation =
                    if (allowed) ActivityInfo.SCREEN_ORIENTATION_FULL_USER else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }
}
