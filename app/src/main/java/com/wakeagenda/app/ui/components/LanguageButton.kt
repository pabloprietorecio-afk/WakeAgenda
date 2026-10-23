package com.wakeagenda.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.Orange

/**
 * Botón grande para cambiar de idioma (español ⇄ inglés). Muestra el idioma activo bajo el icono y, al
 * pulsarlo, guarda el otro idioma y vuelve a abrir la app desde cero para que todo el texto cambie.
 */
@Composable
fun LanguageButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val current = LanguageManager.current(context)
    val label = tr("Cambiar idioma a inglés", "Change language to Spanish")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = {
                LanguageManager.set(context, current.other())
                context.findActivity()?.restartInNewLanguage()
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = Orange, modifier = Modifier.size(28.dp))
            }
        }
        Text(
            current.tag.uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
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
