package com.wakeagenda.app.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.LocalTime

private fun nowText(): String = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }

/** Hora actual «HH:mm» que se actualiza justo al cambiar cada minuto. */
@Composable
fun rememberClockText(): State<String> = produceState(initialValue = nowText()) {
    while (true) {
        val now = LocalTime.now()
        value = nowText()
        delay((60 - now.second) * 1000L - now.nano / 1_000_000L + 50L)
    }
}
