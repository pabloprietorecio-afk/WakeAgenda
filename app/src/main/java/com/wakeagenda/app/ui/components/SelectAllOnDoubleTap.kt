package com.wakeagenda.app.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Texto de una caja como [TextFieldValue] (para poder seleccionarlo entero), sincronizado con [text]: si el texto
 * cambia desde fuera (dictado, sugerencia…) se refleja con el cursor al final.
 */
@Composable
fun rememberFieldValue(text: String): MutableState<TextFieldValue> {
    val state = remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // Solo se copia lo de fuera cuando CAMBIA fuera: mientras el estado llega, lo que se está tecleando no se pisa.
    val seen = remember { mutableStateOf(text) }
    if (text != seen.value) {
        seen.value = text
        if (state.value.text != text) state.value = TextFieldValue(text, TextRange(text.length))
    }
    return state
}

/** Todo el texto seleccionado (para borrarlo o sustituirlo de una vez). */
fun TextFieldValue.allSelected(): TextFieldValue = copy(selection = TextRange(0, text.length))

/**
 * Doble toque en la caja = seleccionar todo su texto (en vez de solo la palabra, que es lo que hace Android). Observa
 * los toques sin quitárselos a la caja (cursor, teclado y menú siguen igual) y, justo después de que la caja marque la
 * palabra, amplía la selección a todo el texto.
 */
fun Modifier.selectAllOnDoubleTap(field: MutableState<TextFieldValue>): Modifier =
    selectAllOnDoubleTap { if (field.value.text.isNotEmpty()) field.value = field.value.allSelected() }

/** Igual que la anterior, para cajas que guardan su texto de otra forma: [onSelectAll] debe seleccionarlo todo. */
fun Modifier.selectAllOnDoubleTap(onSelectAll: () -> Unit): Modifier = composed {
    val scope = rememberCoroutineScope()
    val current = rememberUpdatedState(onSelectAll)
    pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            } ?: return@awaitEachGesture
            if ((second.position - first.position).getDistance() > viewConfiguration.touchSlop * 3) return@awaitEachGesture
            waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            scope.launch {
                // La caja selecciona primero la palabra tocada; un instante después se amplía a todo.
                delay(SELECT_ALL_DELAY_MS)
                current.value()
            }
        }
    }
}

private const val SELECT_ALL_DELAY_MS = 90L
