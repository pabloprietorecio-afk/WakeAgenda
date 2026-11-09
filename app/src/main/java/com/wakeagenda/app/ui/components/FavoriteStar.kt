package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.tr
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.ui.theme.Amber

/** Estrella grande para marcar o desmarcar un canal o emisora como favorito (zona táctil de 52 dp). */
@Composable
fun FavoriteStar(isFavorite: Boolean, name: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onToggle, modifier = modifier.size(52.dp)) {
        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = if (isFavorite) tr(
                "Quitar $name de favoritos",
                "Remove $name from favorites",
                "Retirer $name des favoris",
                "$name aus den Favoriten entfernen",
                "Rimuovi $name dai preferiti",
                "${name} をお気に入りから削除",
            ) else tr(
                "Añadir $name a favoritos",
                "Add $name to favorites",
                "Ajouter $name aux favoris",
                "$name zu den Favoriten hinzufügen",
                "Aggiungi $name ai preferiti",
                "${name} をお気に入りに追加",
            ),
            tint = if (isFavorite) Amber else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(32.dp),
        )
    }
}
