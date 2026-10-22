package com.wakeagenda.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp

/**
 * Pequeña barra de posición en el borde derecho: solo aparece si hay más contenido que desplazar,
 * se ve discreta en reposo y más marcada mientras se desliza.
 */
fun Modifier.scrollIndicator(state: ScrollState): Modifier = composed {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha by animateFloatAsState(
        if (state.isScrollInProgress) 0.6f else 0.28f,
        animationSpec = tween(350),
        label = "scrollbarAlpha",
    )
    drawWithContent {
        drawContent()
        val max = state.maxValue
        if (max > 0) {
            val viewport = size.height
            val content = viewport + max
            val minThumb = 28.dp.toPx()
            val thumb = (viewport * viewport / content).coerceAtLeast(minThumb)
            val y = state.value.toFloat() / max * (viewport - thumb)
            drawThumb(color.copy(alpha = alpha), size.width, y, thumb)
        }
    }
}

fun Modifier.scrollIndicator(state: LazyListState): Modifier = composed {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha by animateFloatAsState(
        if (state.isScrollInProgress) 0.6f else 0.28f,
        animationSpec = tween(350),
        label = "scrollbarAlpha",
    )
    drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isNotEmpty() && (state.canScrollForward || state.canScrollBackward)) {
            val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
            val avg = visible.sumOf { it.size }.toFloat() / visible.size
            val content = avg * info.totalItemsCount
            if (content > viewport && viewport > 0f) {
                val offset = state.firstVisibleItemIndex * avg + state.firstVisibleItemScrollOffset
                val thumb = (viewport * viewport / content).coerceAtLeast(28.dp.toPx())
                val fraction = (offset / (content - viewport)).coerceIn(0f, 1f)
                drawThumb(color.copy(alpha = alpha), size.width, fraction * (viewport - thumb), thumb)
            }
        }
    }
}

/** `verticalScroll` con indicador de posición incluido. */
fun Modifier.scrollWithBar(): Modifier = composed {
    val state = rememberScrollState()
    this.scrollIndicator(state).verticalScroll(state)
}

/**
 * Igual que [scrollWithBar] pero con el estado de scroll en manos de quien llama: así la posición
 * sobrevive aunque la lista salga un momento de la pantalla (p. ej. al abrir el reproductor).
 */
fun Modifier.scrollWithBar(state: ScrollState): Modifier = this.scrollIndicator(state).verticalScroll(state)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawThumb(
    color: androidx.compose.ui.graphics.Color,
    width: Float,
    y: Float,
    height: Float,
) {
    val w = 4.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(width - w - 2.dp.toPx(), y),
        size = Size(w, height),
        cornerRadius = CornerRadius(w / 2, w / 2),
    )
}
