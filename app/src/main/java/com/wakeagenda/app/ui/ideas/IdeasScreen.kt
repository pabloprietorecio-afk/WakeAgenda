package com.wakeagenda.app.ui.ideas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.GreenSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.ui.theme.Pink
import com.wakeagenda.app.ui.theme.PinkSoft

private enum class IdeaKind(val label: String) { ALL("Todas"), GIFT("Regalos"), CELEBRATION("Celebrar") }

private data class Idea(
    val kind: IdeaKind,
    val title: String,
    val text: String,
    val icon: ImageVector,
    val accent: Color,
    val soft: Color,
)

/** Ideas estáticas de ejemplo; la versión con sugerencias personalizadas llegará más adelante. */
private val ideas = listOf(
    Idea(IdeaKind.GIFT, "Experiencia a dos", "Una cena, un taller o una escapada corta: recuerdos en lugar de objetos.", Icons.Rounded.CardGiftcard, Pink, PinkSoft),
    Idea(IdeaKind.GIFT, "Libro dedicado", "Elige un título que le encaje y escribe unas líneas en la primera página.", Icons.Rounded.CardGiftcard, Blue, BlueSoft),
    Idea(IdeaKind.GIFT, "Cesta de autocuidado", "Velas, infusiones y un buen jabón: un detalle sencillo que siempre acierta.", Icons.Rounded.Spa, Green, GreenSoft),
    Idea(IdeaKind.CELEBRATION, "Cena sorpresa", "Reserva en su restaurante favorito o cocina en casa con velas y su música.", Icons.Rounded.Restaurant, Orange, OrangeSoft),
    Idea(IdeaKind.CELEBRATION, "Tarta casera", "Hornea su sabor preferido y añade una vela: pequeño, personal e inolvidable.", Icons.Rounded.Cake, Amber, AmberSoft),
    Idea(IdeaKind.CELEBRATION, "Álbum de recuerdos", "Reúne fotos del año y prepara una pequeña presentación para brindar.", Icons.Rounded.Celebration, Pink, PinkSoft),
)

@Composable
fun IdeasScreen() {
    var filter by rememberSaveable { mutableStateOf(IdeaKind.ALL) }
    val shown = ideas.filter { filter == IdeaKind.ALL || it.kind == filter }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader("Ideas", "Regalos y celebraciones para cumpleaños y aniversarios")

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IdeaKind.entries.forEach { kind ->
                val selected = kind == filter
                Surface(
                    onClick = { filter = kind },
                    shape = RoundedCornerShape(22.dp),
                    color = if (selected) AmberSoft else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (selected) Amber else MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        kind.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
        ) {
            items(shown, key = { it.title }) { idea ->
                SoftCard(container = idea.soft) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(idea.icon, tint = idea.accent, background = Color.White, size = 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(idea.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(idea.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
