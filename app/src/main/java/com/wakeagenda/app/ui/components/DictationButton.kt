package com.wakeagenda.app.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft

/**
 * Micrófono para dictar texto con el cuadro de voz del sistema (en el idioma de la app). No necesita permiso propio de
 * micrófono: lo gestiona la app de reconocimiento de voz del móvil, que es quien oye el audio.
 * [onResult] recibe lo dictado, ya sin espacios sobrantes.
 *
 * Al pulsarlo se llama a [onStart] (las cajas lo usan para vaciarse: lo dictado sustituye a lo escrito). Si el
 * dictado se cierra sin texto (atrás, silencio, error) se llama a [onCancel], para devolver lo que había y no perder
 * nada por un toque sin querer.
 */
@Composable
fun DictationButton(
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    onStart: () -> Unit = {},
    onCancel: () -> Unit = {},
    /** true: abre el dictado nada más aparecer (el micrófono del widget «Mi día» lleva a un evento nuevo ya dictando). */
    autoStart: Boolean = false,
    /** true: textos largos con pausas (notas): se espera algo más de silencio antes de dar el dictado por acabado. */
    longPauses: Boolean = false,
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        } else null
        // Los números dictados en palabras pasan a cifras («cuarenta y cinco» → «45»): así se buscan bien las direcciones.
        if (spoken != null) onResult(SpokenNumbers.toDigits(spoken)) else onCancel()
    }
    val description = tr("Dictar por voz", "Dictate with your voice", "Dicter à la voix", "Per Sprache diktieren", "Detta a voce", "音声で入力")
    val start: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, appLocale().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (longPauses) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4_000L)
            }
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                tr("Habla ahora", "Speak now", "Parle maintenant", "Sprich jetzt", "Parla ora", "話してください"),
            )
        }
        onStart()
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            onCancel()
            Toast.makeText(
                context,
                tr(
                    "Este móvil no tiene reconocimiento de voz.",
                    "This phone has no speech recognition.",
                    "Ce téléphone n’a pas de reconnaissance vocale.",
                    "Dieses Handy hat keine Spracherkennung.",
                    "Questo telefono non ha il riconoscimento vocale.",
                    "このスマホには音声認識がありません。",
                ),
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    androidx.compose.runtime.LaunchedEffect(autoStart) { if (autoStart) start() }
    IconButton(
        onClick = start,
        modifier = modifier.size(size),
        colors = IconButtonDefaults.iconButtonColors(containerColor = BlueSoft, contentColor = Blue),
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = description, modifier = Modifier.size(size * 0.55f))
    }
}

/** Lo dictado como texto nuevo de la caja (sustituye a lo que hubiera), con la primera letra en mayúscula. */
fun dictatedText(spoken: String): String = appendDictated("", spoken)

/** Añade lo dictado al texto que ya hay (con un espacio) y, si el campo estaba vacío, pone la primera letra en mayúscula. */
fun appendDictated(current: String, spoken: String): String {
    val said = spoken.trim()
    if (said.isEmpty()) return current
    val first = said.replaceFirstChar { it.uppercase() }
    return if (current.isBlank()) first else current.trimEnd() + " " + said
}
