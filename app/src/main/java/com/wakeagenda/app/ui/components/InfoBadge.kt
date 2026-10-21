package com.wakeagenda.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Botón de información clásico: círculo con degradado, aro claro, sombra suave y una «i» con serifa.
 * Abierto = relleno; cerrado = solo contorno con el color de acento.
 */
@Composable
fun InfoBadge(
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    val deep = lerp(accent, Color.Black, 0.25f)
    Box(
        modifier
            .size(44.dp)
            .semantics { contentDescription = description; role = Role.Button }
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .shadow(if (active) 6.dp else 2.dp, CircleShape, ambientColor = accent, spotColor = accent)
                .clip(CircleShape)
                .then(
                    if (active) Modifier.background(Brush.linearGradient(listOf(accent, deep)))
                    else Modifier.background(MaterialTheme.colorScheme.surface),
                )
                .border(2.dp, if (active) Color.White.copy(alpha = 0.7f) else accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "i",
                color = if (active) Color.White else accent,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
