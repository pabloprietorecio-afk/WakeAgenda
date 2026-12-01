package com.wakeagenda.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/*
 * Adaptación automática al tamaño de letra del sistema y al ancho de pantalla.
 *
 * No se bloquea la escala de letra (accesibilidad): las pantallas cambian de forma cuando el texto no cabe.
 * La medida clave es el «ancho efectivo» = ancho de pantalla en dp / escala de letra. Con letra grande en un
 * móvil normal baja de ~330 y entonces lo que iba lado a lado pasa a ir apilado.
 */

/** Escala de letra del sistema (1.0 = normal; Android 14+ llega hasta 2.0). */
@Composable
fun fontScale(): Float = LocalDensity.current.fontScale

/** true cuando la letra del sistema es claramente grande (≥ 130 %). */
@Composable
fun isLargeText(): Boolean = fontScale() >= 1.3f

/** Ancho de pantalla en dp dividido por la escala de letra: cuántos «caracteres normales» caben a lo ancho. */
@Composable
fun effectiveWidthDp(): Float = LocalConfiguration.current.screenWidthDp / fontScale()

/** true cuando conviene apilar en vertical lo que normalmente va en dos columnas. */
@Composable
fun shouldStack(threshold: Float = 330f): Boolean = effectiveWidthDp() < threshold

/**
 * Texto que se encoge (hasta [minFontSize]) en lugar de partir palabras o cortarse.
 * Equivale al autoSize de Compose 1.8, que este proyecto aún no usa (BOM 2024.10).
 */
@Composable
fun AutoShrinkText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1,
    minFontSize: TextUnit = 10.sp,
    textAlign: TextAlign? = null,
) {
    val base = if (style.fontSize.isSpecified) style else style.copy(fontSize = 14.sp)
    var current by remember(text, base) { mutableStateOf(base) }
    var ready by remember(text, base) { mutableStateOf(false) }
    Text(
        text,
        style = current,
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        softWrap = maxLines > 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { result ->
            val overflows = result.hasVisualOverflow || (maxLines > 1 && result.isLineEllipsized(result.lineCount - 1))
            if (overflows && current.fontSize.value * 0.92f >= minFontSize.value) {
                val size = current.fontSize * 0.92f
                current = current.copy(
                    fontSize = size,
                    lineHeight = if (current.lineHeight.isSpecified) size * 1.2f else current.lineHeight,
                )
            } else {
                ready = true
            }
        },
    )
}

/**
 * Dos bloques lado a lado o, si [stack], uno encima de otro a todo el ancho.
 * Cada bloque recibe el Modifier que debe usar como «flexible»: en fila, weight(1f) (y alto igualado si
 * [equalHeight]); apilado, fillMaxWidth(). Un bloque no flexible ([secondFlexible] = false) se queda a su
 * tamaño: pegado a la derecha en fila y centrado al apilar.
 */
@Composable
fun StackOrRow(
    stack: Boolean,
    modifier: Modifier = Modifier,
    spacing: Dp,
    equalHeight: Boolean = false,
    secondFlexible: Boolean = false,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (stack) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
            first(Modifier.fillMaxWidth())
            if (secondFlexible) {
                second(Modifier.fillMaxWidth())
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { second(Modifier) }
            }
        }
    } else {
        Row(
            modifier.then(if (equalHeight) Modifier.height(IntrinsicSize.Max) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val flex = Modifier.weight(1f).then(if (equalHeight) Modifier.fillMaxHeight() else Modifier)
            first(flex)
            second(if (secondFlexible) flex else Modifier)
        }
    }
}
