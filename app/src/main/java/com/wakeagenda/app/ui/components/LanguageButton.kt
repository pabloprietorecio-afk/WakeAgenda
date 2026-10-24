package com.wakeagenda.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import com.wakeagenda.app.i18n.AppLanguage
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
 * Botón redondo con la bandera del idioma activo (España o Reino Unido). Al pulsarlo cambia al otro idioma y
 * reinicia la app para que todo el texto cambie, igual que [LanguageButton].
 */
@Composable
fun LanguageFlagButton(modifier: Modifier = Modifier, size: Dp = 46.dp) {
    val context = LocalContext.current
    val current = LanguageManager.current(context)
    val label = tr("Cambiar idioma a inglés", "Change language to Spanish")
    Surface(
        onClick = {
            LanguageManager.set(context, current.other())
            context.findActivity()?.restartInNewLanguage()
        },
        shape = CircleShape,
        color = Color.Transparent,
        shadowElevation = 4.dp,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = label },
    ) {
        Canvas(
            Modifier
                .size(size)
                .clip(CircleShape)
                .border(2.dp, Color.White, CircleShape),
        ) {
            if (current == AppLanguage.ES) drawSpain() else drawUnitedKingdom()
        }
    }
}

/** Rojigualda en franjas 1:2:1, sin escudo (a este tamaño no se distinguiría). */
private fun DrawScope.drawSpain() {
    val red = Color(0xFFAA151B)
    drawRect(red, Offset.Zero, Size(size.width, size.height))
    drawRect(Color(0xFFF1BF00), Offset(0f, size.height * 0.25f), Size(size.width, size.height * 0.5f))
}

/** Union Jack simplificada: fondo azul, aspas blancas y rojas y cruz blanca y roja. */
private fun DrawScope.drawUnitedKingdom() {
    val s = size.width
    drawRect(Color(0xFF012169), Offset.Zero, size)
    val a = Offset.Zero
    val b = Offset(s, s)
    val c = Offset(s, 0f)
    val d = Offset(0f, s)
    drawLine(Color.White, a, b, strokeWidth = s * 0.2f)
    drawLine(Color.White, c, d, strokeWidth = s * 0.2f)
    drawLine(Color(0xFFC8102E), a, b, strokeWidth = s * 0.07f)
    drawLine(Color(0xFFC8102E), c, d, strokeWidth = s * 0.07f)
    drawLine(Color.White, Offset(s / 2f, 0f), Offset(s / 2f, s), strokeWidth = s * 0.34f)
    drawLine(Color.White, Offset(0f, s / 2f), Offset(s, s / 2f), strokeWidth = s * 0.34f)
    drawLine(Color(0xFFC8102E), Offset(s / 2f, 0f), Offset(s / 2f, s), strokeWidth = s * 0.2f)
    drawLine(Color(0xFFC8102E), Offset(0f, s / 2f), Offset(s, s / 2f), strokeWidth = s * 0.2f)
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
