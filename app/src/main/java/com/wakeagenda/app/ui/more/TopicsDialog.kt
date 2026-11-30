package com.wakeagenda.app.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.daily.InterestProfile
import com.wakeagenda.app.daily.NewsTopic
import com.wakeagenda.app.daily.TopicChoice
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.Orange

/** Resumen corto de los temas elegidos para la fila de Ajustes. */
fun topicsSummary(choices: Map<NewsTopic, TopicChoice>): String {
    val liked = NewsTopic.entries.filter { choices[it] == TopicChoice.LIKED }
    return when {
        liked.isEmpty() -> tr("Todos por igual", "All equally", "Tous pareil", "Alle gleich", "Tutti uguali", "すべて同じ")
        liked.size <= 2 -> liked.joinToString(", ") { it.label }
        else -> tr("${liked.size} temas", "${liked.size} topics", "${liked.size} thèmes", "${liked.size} Themen", "${liked.size} temi", "${liked.size} 件のテーマ")
    }
}

/**
 * Temas de las noticias del día: tocar cada tema lo cambia entre «normal», «me interesa» (sale antes) y «no me interesa»
 * (no sale). Además la app aprende sola con las noticias que abres. Todo se queda en el móvil.
 */
@Composable
fun TopicsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    InterestProfile.load(context)
    val choices by InterestProfile.choices.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Temas que te interesan", "Topics you like", "Thèmes qui t’intéressent", "Themen, die dich interessieren", "Temi che ti interessano", "興味のあるテーマ")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr(
                        "Toca un tema para que salga antes (♥) o para no verlo. La app también aprende con las noticias que abres. Tus gustos no salen del móvil.",
                        "Tap a topic to see it first (♥) or to hide it. The app also learns from the stories you open. Your tastes never leave your phone.",
                        "Touche un thème pour le voir en premier (♥) ou pour le masquer. L’app apprend aussi des articles que tu ouvres. Tes goûts ne quittent pas ton téléphone.",
                        "Tippe auf ein Thema, um es zuerst zu sehen (♥) oder es auszublenden. Die App lernt auch aus den Artikeln, die du öffnest. Deine Vorlieben bleiben auf dem Handy.",
                        "Tocca un tema per vederlo per primo (♥) o per nasconderlo. L’app impara anche dalle notizie che apri. I tuoi gusti non escono dal telefono.",
                        "テーマをタップすると先に表示（♥）または非表示にできます。開いた記事からもアプリが学習します。好みはスマホの外に出ません。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NewsTopic.entries.forEach { topic ->
                    val choice = choices[topic] ?: TopicChoice.NEUTRAL
                    TopicRow(topic, choice) {
                        val next = when (choice) {
                            TopicChoice.NEUTRAL -> TopicChoice.LIKED
                            TopicChoice.LIKED -> TopicChoice.MUTED
                            TopicChoice.MUTED -> TopicChoice.NEUTRAL
                        }
                        InterestProfile.setChoice(context, topic, next)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Listo", "Done", "OK", "Fertig", "Fatto", "完了"), style = MaterialTheme.typography.titleMedium)
            }
        },
    )
}

@Composable
private fun TopicRow(topic: NewsTopic, choice: TopicChoice, onClick: () -> Unit) {
    val (icon, tint, background, state) = when (choice) {
        TopicChoice.LIKED -> Quad(Icons.Rounded.Favorite, Orange, Orange.copy(alpha = 0.14f),
            tr("Me interesa", "I like it", "J’aime", "Gefällt mir", "Mi interessa", "好き"))
        TopicChoice.MUTED -> Quad(Icons.Rounded.Block, MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            tr("No me interesa", "Hide", "Masquer", "Ausblenden", "Nascondi", "非表示"))
        TopicChoice.NEUTRAL -> Quad(Icons.Rounded.RadioButtonUnchecked, MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            tr("Normal", "Normal", "Normal", "Normal", "Normale", "普通"))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            topic.label,
            style = MaterialTheme.typography.titleMedium,
            color = if (choice == TopicChoice.MUTED) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(state, style = MaterialTheme.typography.labelLarge, color = tint, modifier = Modifier.padding(end = 8.dp))
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

private data class Quad(val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Color, val background: Color, val state: String)
