package com.wakeagenda.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.i18n.tr

/** Morado de todo lo que hace la IA, el mismo icono «IA» en toda la app. */
val AiPurple = Color(0xFF7C4DFF)
val AiPurpleLight = Color(0xFFA37BFF)

/** Icono morado con «IA» (en inglés «AI»): marca los sitios donde interviene la inteligencia artificial. */
@Composable
fun AiBadge(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(Brush.linearGradient(listOf(AiPurpleLight, AiPurple))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            tr("IA", "AI", "IA", "KI", "IA", "AI"),
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.4f).sp,
            letterSpacing = 0.5.sp,
        )
    }
}
