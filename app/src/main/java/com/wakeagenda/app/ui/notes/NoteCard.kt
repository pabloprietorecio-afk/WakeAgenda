package com.wakeagenda.app.ui.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.domain.model.EventArt
import com.wakeagenda.app.domain.model.EventArtPicker
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.notes.NoteColors
import com.wakeagenda.app.ui.agenda.ArtInk
import com.wakeagenda.app.ui.agenda.style

/** Tema (dibujo y fondo) de una nota según lo que dice: «avisar a mamá» → familia, «comprar tomates» → compras… */
internal fun noteArt(text: String): EventArt = EventArtPicker.pickForNote(text)

/**
 * Un pósit ilustrado: el fondo y el dibujo salen del tema de la nota (como las tarjetas de la agenda), arriba la tira
 * adhesiva del color elegido y abajo a la derecha la esquina doblada del mismo color. Si está fijada, la chincheta roja.
 *
 * [wide]: a todo el ancho (vista de lista o aviso de «Apuntado»), con el dibujo a la derecha; si no (dos columnas), el
 * dibujo va arriba como una cabecera y el texto debajo.
 */
@Composable
fun NoteCard(
    text: String,
    color: Int,
    pinned: Boolean,
    wide: Boolean,
    modifier: Modifier = Modifier,
    maxLines: Int = if (wide) 6 else 10,
    onClick: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
) {
    val art = remember(text) { noteArt(text).style() }
    val fill = art.background
    val tape = Color(NoteColors.backgrounds[NoteColors.safe(color)])
    val fold = Color(NoteColors.accents[NoteColors.safe(color)])
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (wide) 92.dp else 150.dp)
            .clip(shape)
            .background(fill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (wide) {
            // Dibujo a la derecha, fundido hacia el texto (como las tarjetas de la agenda).
            Box(Modifier.matchParentSize()) {
                Image(
                    painterResource(art.image),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.CenterEnd,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.62f),
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(0f to fill, 0.40f to fill, 0.55f to fill.copy(alpha = 0.7f), 0.72f to fill.copy(alpha = 0f), 1f to fill.copy(alpha = 0f)),
                    ),
                )
            }
            NoteText(text, maxLines, Modifier.fillMaxWidth(0.68f).padding(start = 14.dp, end = 6.dp, top = 18.dp, bottom = 16.dp))
        } else {
            Column(Modifier.fillMaxWidth()) {
                // Cabecera con el dibujo, fundida hacia el fondo de la nota.
                Box(Modifier.fillMaxWidth().height(74.dp)) {
                    Image(
                        painterResource(art.image),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.CenterEnd,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to fill.copy(alpha = 0f), 1f to fill)))
                }
                NoteText(text, maxLines, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 18.dp))
            }
        }
        // Tira adhesiva del color elegido.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(7.dp).background(tape))
        // Esquina doblada.
        Canvas(Modifier.align(Alignment.BottomEnd).size(24.dp)) {
            val path = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, 0f)
                lineTo(size.width, 0f)
                close()
            }
            drawPath(path, fold)
        }
        if (onTogglePin != null || pinned) {
            val label = if (pinned) tr("Soltar", "Unpin", "Détacher", "Lösen", "Sblocca", "固定を解除")
            else tr("Fijar arriba", "Pin to top", "Épingler en haut", "Oben anheften", "Fissa in alto", "上に固定")
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 6.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.75f))
                    .then(if (onTogglePin != null) Modifier.clickable(onClick = onTogglePin) else Modifier)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = null,
                    tint = if (pinned) Color(0xFFE5484D) else ArtInk.copy(alpha = 0.45f),
                    modifier = Modifier.size(19.dp).rotate(30f),
                )
            }
        }
    }
}

@Composable
private fun NoteText(text: String, maxLines: Int, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        color = ArtInk,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
