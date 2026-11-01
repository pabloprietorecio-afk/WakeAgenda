package com.wakeagenda.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Botón cuadrado redondeado con un icono grande y una insignia pequeña en la esquina (+, rayo, flecha atrás). */
@Composable
fun QuickActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badge: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(com.wakeagenda.app.ui.theme.OrangeSoft)
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = com.wakeagenda.app.ui.theme.Orange, modifier = Modifier.size(32.dp))
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(20.dp).clip(CircleShape)
                .background(com.wakeagenda.app.ui.theme.Orange),
            contentAlignment = Alignment.Center,
        ) { Icon(badge, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
    }
}
