package com.wakeagenda.app.ui.stats

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.quiz.CategoryStat
import com.wakeagenda.app.quiz.Stats
import com.wakeagenda.app.quiz.StatsRepository
import com.wakeagenda.app.quiz.StatsSummary
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.trivia.accent
import com.wakeagenda.app.ui.trivia.emoji
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(repository: StatsRepository) : ViewModel() {
    val summary: StateFlow<StatsSummary> = repository.observeSummary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Stats.summarize(emptyList()))
}

@Composable
fun StatsScreen(onBack: () -> Unit, onPlay: () -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val s by viewModel.summary.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .scrollWithBar()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(
                    "Volver",
                    "Back",
                    "Retour",
                    "Zurück",
                    "Indietro",
                    "戻る",
                ), modifier = Modifier.size(30.dp))
            }
            Text(tr(
                "Estadísticas",
                "Statistics",
                "Statistiques",
                "Statistik",
                "Statistiche",
                "統計",
            ), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        LevelCard(s)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(tr("Respondidas", "Answered", "Réponses", "Beantwortet", "Risposte", "回答数"), s.answered.toString(), Modifier.weight(1f))
            StatTile(tr("Aciertos", "Correct", "Bonnes réponses", "Richtig", "Corrette", "正解数"), "${(s.accuracy * 100).toInt()}%", Modifier.weight(1f))
        }
        Text(tr(
            "Por categoría",
            "By category",
            "Par catégorie",
            "Nach Kategorie",
            "Per categoria",
            "カテゴリ別",
        ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        s.byCategory.forEach { CategoryRow(it) }
        BigButton(
            text = tr("Jugar al Trivial", "Play Trivia", "Jouer au quiz", "Quiz spielen", "Gioca al quiz", "トリビアで遊ぶ"),
            onClick = onPlay,
            icon = Icons.Rounded.SportsEsports,
            style = ButtonStyle.Blue,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LevelCard(s: StatsSummary) {
    SoftCard {
      Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(76.dp).clip(CircleShape).background(Amber),
                contentAlignment = Alignment.Center,
            ) {
                Text(s.level.number.toString(), style = MaterialTheme.typography.headlineLarge, color = Color.White)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(tr(
                    "Nivel ${s.level.number} · ${s.level.title}",
                    "Level ${s.level.number} · ${s.level.title}",
                    "Niveau ${s.level.number} · ${s.level.title}",
                    "Level ${s.level.number} · ${s.level.title}",
                    "Livello ${s.level.number} · ${s.level.title}",
                    "レベル ${s.level.number} · ${s.level.title}",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text("${s.xp} XP", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        val span = (s.level.xpForNext - s.level.xpForThis).coerceAtLeast(1)
        val fraction = ((s.xp - s.level.xpForThis).toFloat() / span).coerceIn(0f, 1f)
        Bar(fraction, Amber)
        Text(
            tr(
                "Te faltan ${s.level.xpForNext - s.xp} XP para el nivel ${s.level.number + 1}",
                "${s.level.xpForNext - s.xp} XP to go for level ${s.level.number + 1}",
                "Encore ${s.level.xpForNext - s.xp} XP pour le niveau ${s.level.number + 1}",
                "Noch ${s.level.xpForNext - s.xp} XP bis Level ${s.level.number + 1}",
                "Ancora ${s.level.xpForNext - s.xp} XP per il livello ${s.level.number + 1}",
                "レベル ${s.level.number + 1} まであと ${s.level.xpForNext - s.xp} XP",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
      }
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(RoundedCornerShape(7.dp)).background(color))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    SoftCard(modifier = modifier) {
        Column {
            Text(value, style = MaterialTheme.typography.headlineLarge, color = Orange, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CategoryRow(stat: CategoryStat) {
    SoftCard(contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stat.category.emoji(), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(
                        stat.category.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(tr(
                        "${stat.score} pts",
                        "${stat.score} pts",
                        "${stat.score} pts",
                        "${stat.score} Pkt.",
                        "${stat.score} pt",
                        "${stat.score} 点",
                    ), style = MaterialTheme.typography.titleMedium, color = stat.category.accent())
                }
                Spacer(Modifier.height(6.dp))
                Bar(stat.accuracy, stat.category.accent())
                Text(
                    if (stat.answered == 0) tr(
                        "Aún sin respuestas",
                        "No answers yet",
                        "Aucune réponse pour l’instant",
                        "Noch keine Antworten",
                        "Ancora nessuna risposta",
                        "まだ回答がありません",
                    ) else tr(
                        "${stat.correct} de ${stat.answered} aciertos",
                        "${stat.correct} of ${stat.answered} correct",
                        "${stat.correct} bonnes réponses sur ${stat.answered}",
                        "${stat.correct} von ${stat.answered} richtig",
                        "${stat.correct} corrette su ${stat.answered}",
                        "${stat.answered} 問中 ${stat.correct} 問正解",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
