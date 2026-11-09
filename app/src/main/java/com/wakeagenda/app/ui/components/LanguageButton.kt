package com.wakeagenda.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.i18n.tr

/**
 * Selector de idioma discreto para la pantalla «Más»: globo apagado y el código del idioma activo (ES, EN, FR, DE o IT).
 * Al pulsarlo abre la lista de idiomas; al elegir otro, la app se reinicia para que todo el texto cambie.
 */
@Composable
fun LanguageChip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val current = LanguageManager.current(context)
    var picking by remember { mutableStateOf(false) }
    val label = tr("Cambiar idioma", "Change language", "Changer de langue", "Sprache ändern", "Cambia lingua", "言語を変更")
    Surface(
        onClick = { picking = true },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = modifier.heightIn(min = 40.dp).semantics { contentDescription = label },
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text(
                current.tag.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (picking) LanguagePickerDialog(onDismiss = { picking = false })
}

/** Ventana con los idiomas disponibles. Al elegir uno distinto, se guarda y la app se reinicia en ese idioma. */
@Composable
fun LanguagePickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = LanguageManager.current(context)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Idioma", "Language", "Langue", "Sprache", "Lingua", "言語")) },
        text = {
            LanguageChoices(
                selected = current,
                onSelect = { language ->
                    onDismiss()
                    changeLanguage(context, language)
                },
                modifier = Modifier.scrollWithBar(),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), style = MaterialTheme.typography.titleMedium)
            }
        },
    )
}

/**
 * Los idiomas, uno por fila, cada uno escrito en su propio idioma para que cualquiera encuentre el suyo.
 * Lo usan la ventana de idiomas de «Más» y la pantalla de bienvenida.
 */
@Composable
fun LanguageChoices(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Orange,
    columns: Int = 1,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppLanguage.entries.chunked(columns).forEach { rowLanguages ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowLanguages.forEach { language ->
                    val isSelected = language == selected
                    Surface(
                        onClick = { onSelect(language) },
                        shape = RoundedCornerShape(22.dp),
                        color = if (isSelected) accent else MaterialTheme.colorScheme.surface,
                        contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(language.nativeName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            if (isSelected) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(28.dp))
                        }
                    }
                }
                // Si la última fila queda corta, se reserva el hueco para que los botones no se estiren.
                repeat(columns - rowLanguages.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Guarda el idioma elegido y reinicia la app para que todos los textos cambien. No hace nada si ya es el activo. */
fun changeLanguage(context: Context, language: AppLanguage) {
    if (LanguageManager.current(context) == language) return
    LanguageManager.set(context, language)
    context.findActivity()?.restartInNewLanguage()
}

/**
 * Abre de nuevo la pantalla principal en una tarea limpia. No basta con recrear la actividad: Android
 * conserva los ViewModel y los textos que ya tenían calculados en el idioma anterior.
 */
fun Activity.restartInNewLanguage() {
    val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    startActivity(launch)
    finish()
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
