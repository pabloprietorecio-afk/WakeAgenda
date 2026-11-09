package com.wakeagenda.app.ui.trivia

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import com.wakeagenda.app.quiz.AnswerSource
import com.wakeagenda.app.quiz.QuestionHistory
import com.wakeagenda.app.quiz.Scoring
import com.wakeagenda.app.quiz.Stats
import com.wakeagenda.app.quiz.StatsRepository
import com.wakeagenda.app.quiz.StatsSummary
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.TutorButton
import com.wakeagenda.app.ui.premium.findActivity
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.SuccessGreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

enum class TriviaPhase { MENU, PLAYING, RESULT }

data class TriviaUiState(
    val phase: TriviaPhase = TriviaPhase.MENU,
    /** null = mezcla de todas las categorías. */
    val category: QuestionCategory? = null,
    val question: Question? = null,
    val index: Int = 0,
    val selected: Int? = null,
    /** Puntos de la última respuesta (+10 / −5), para mostrarlos al instante. */
    val lastDelta: Int? = null,
    val correct: Int = 0,
    val points: Int = 0,
) {
    val total: Int get() = Scoring.TRIVIA_ROUND_SIZE
}

@HiltViewModel
class TriviaViewModel @Inject constructor(
    private val stats: StatsRepository,
    private val history: QuestionHistory,
) : ViewModel() {

    private val _state = MutableStateFlow(TriviaUiState())
    val state: StateFlow<TriviaUiState> = _state.asStateFlow()

    val summary: StateFlow<StatsSummary> = stats.observeSummary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Stats.summarize(emptyList()))

    private val rnd = Random(System.nanoTime())
    private val roundTexts = mutableSetOf<String>()

    fun start(category: QuestionCategory?) {
        roundTexts.clear()
        _state.value = TriviaUiState(phase = TriviaPhase.PLAYING, category = category, question = nextQuestion(category))
    }

    private fun nextQuestion(category: QuestionCategory?): Question {
        val cat = category ?: QuestionCategory.entries.random(rnd)
        val q = QuestionGenerator.random(cat, rnd, history.recentTexts() + roundTexts)
        roundTexts += q.text
        history.markSeen(q.text)
        return q
    }

    fun answer(option: Int) {
        val s = _state.value
        val q = s.question ?: return
        if (s.selected != null || s.phase != TriviaPhase.PLAYING) return
        val ok = option == q.correctIndex
        _state.update { it.copy(selected = option) }
        viewModelScope.launch {
            val delta = stats.record(q.category, ok, AnswerSource.TRIVIA)
            _state.update {
                it.copy(lastDelta = delta, correct = it.correct + if (ok) 1 else 0, points = it.points + delta)
            }
        }
    }

    /** Pasa a la siguiente pregunta (o al resultado) cuando el usuario lo pide: así tiene tiempo de leer la ficha del tutor. */
    fun next() {
        _state.update { st ->
            if (st.selected == null) st
            else if (st.index + 1 >= st.total) st.copy(phase = TriviaPhase.RESULT, selected = null, lastDelta = null)
            else st.copy(index = st.index + 1, question = nextQuestion(st.category), selected = null, lastDelta = null)
        }
    }

    fun backToMenu() {
        _state.value = TriviaUiState()
    }
}

@Composable
fun TriviaScreen(onBack: () -> Unit, viewModel: TriviaViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    // Publicidad: cada 5 preguntas, un intersticial al pasar a la siguiente (nunca con Premium ni sin consentimiento).
    val adsViewModel: com.wakeagenda.app.ads.AdsViewModel = hiltViewModel()
    val activity = androidx.compose.ui.platform.LocalContext.current.findActivity()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .scrollWithBar()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { if (state.phase == TriviaPhase.PLAYING) viewModel.backToMenu() else onBack() },
                modifier = Modifier.size(52.dp),
            ) {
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
                "Trivial",
                "Trivia",
                "Quiz",
                "Quiz",
                "Quiz",
                "トリビア",
            ), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        when (state.phase) {
            TriviaPhase.MENU -> Menu(summary, viewModel::start)
            TriviaPhase.PLAYING -> Playing(
                state,
                onAnswer = { option ->
                    if (state.selected == null) adsViewModel.onTriviaAnswered()
                    viewModel.answer(option)
                },
                onNext = { adsViewModel.onTriviaNext(activity) { viewModel.next() } },
            )
            TriviaPhase.RESULT -> Result(state, onAgain = { viewModel.start(state.category) }, onMenu = viewModel::backToMenu)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Menu(summary: StatsSummary, onStart: (QuestionCategory?) -> Unit) {
    Text(
        tr(
            "Rondas de ${Scoring.TRIVIA_ROUND_SIZE} preguntas. Acertar suma ${Scoring.TRIVIA_CORRECT} puntos en la categoría; fallar resta ${-Scoring.TRIVIA_WRONG}.",
            "Rounds of ${Scoring.TRIVIA_ROUND_SIZE} questions. A correct answer adds ${Scoring.TRIVIA_CORRECT} points to the category; a wrong one subtracts ${-Scoring.TRIVIA_WRONG}.",
            "Manches de ${Scoring.TRIVIA_ROUND_SIZE} questions. Une bonne réponse ajoute ${Scoring.TRIVIA_CORRECT} points à la catégorie\u00A0; une mauvaise en retire ${-Scoring.TRIVIA_WRONG}.",
            "Runden mit ${Scoring.TRIVIA_ROUND_SIZE} Fragen. Eine richtige Antwort bringt der Kategorie ${Scoring.TRIVIA_CORRECT} Punkte, eine falsche zieht ${-Scoring.TRIVIA_WRONG} ab.",
            "Round da ${Scoring.TRIVIA_ROUND_SIZE} domande. Una risposta corretta aggiunge ${Scoring.TRIVIA_CORRECT} punti alla categoria; una sbagliata ne toglie ${-Scoring.TRIVIA_WRONG}.",
            "1 ラウンド ${Scoring.TRIVIA_ROUND_SIZE} 問。正解するとカテゴリに ${Scoring.TRIVIA_CORRECT} 点加算、不正解だと ${-Scoring.TRIVIA_WRONG} 点減点されます。",
        ),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    BigButton(tr(
        "Mezcla de todo",
        "Mix of everything",
        "Un peu de tout",
        "Von allem etwas",
        "Un po’ di tutto",
        "全部ミックス",
    ), { onStart(null) }, Modifier.fillMaxWidth(), ButtonStyle.Orange)
    summary.byCategory.forEach { stat ->
        SoftCard(onClick = { onStart(stat.category) }, contentPadding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stat.category.emoji(), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(14.dp))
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
        }
    }
}

@Composable
private fun Playing(state: TriviaUiState, onAnswer: (Int) -> Unit, onNext: () -> Unit) {
    val q = state.question ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${q.category.emoji()} ${q.category.label}",
            style = MaterialTheme.typography.titleMedium,
            color = q.category.accent(),
            modifier = Modifier.weight(1f),
        )
        Text("${state.index + 1}/${state.total}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SoftCard {
        Text(q.displayText, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
    }
    q.options.forEachIndexed { i, option ->
        val answered = state.selected != null
        val container = when {
            !answered -> MaterialTheme.colorScheme.surface
            i == q.correctIndex -> SuccessGreen.copy(alpha = 0.22f)
            i == state.selected -> MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
            else -> MaterialTheme.colorScheme.surface
        }
        SoftCard(
            onClick = { if (!answered) onAnswer(i) },
            container = container,
            contentPadding = 16.dp,
        ) {
            Text(
                option,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
            )
        }
    }
    state.lastDelta?.let { delta ->
        Text(
            if (delta >= 0) tr(
                "+$delta puntos",
                "+$delta points",
                "+$delta points",
                "+$delta Punkte",
                "+$delta punti",
                "+${delta} 点",
            ) else tr(
                "$delta puntos",
                "$delta points",
                "$delta points",
                "$delta Punkte",
                "$delta punti",
                "${delta} 点",
            ),
            style = MaterialTheme.typography.headlineMedium,
            color = if (delta >= 0) SuccessGreen else MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    // Tras responder: el tutor (qué o quién es el tema) y la flecha para pasar a la siguiente pregunta.
    if (state.selected != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            TutorButton(q, answered = true)
            BigButton(
                text = if (state.index + 1 >= state.total) tr(
                    "Resultado",
                    "Result",
                    "Résultat",
                    "Ergebnis",
                    "Risultato",
                    "結果",
                ) else tr("Siguiente", "Next", "Suivante", "Weiter", "Avanti", "次へ"),
                onClick = onNext,
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                style = ButtonStyle.Orange,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Result(state: TriviaUiState, onAgain: () -> Unit, onMenu: () -> Unit) {
    SoftCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr(
                "¡Ronda terminada!",
                "Round over!",
                "Manche terminée\u00A0!",
                "Runde beendet!",
                "Round terminato!",
                "ラウンド終了！",
            ), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(tr(
                "${state.correct} de ${state.total} aciertos",
                "${state.correct} of ${state.total} correct",
                "${state.correct} bonnes réponses sur ${state.total}",
                "${state.correct} von ${state.total} richtig",
                "${state.correct} corrette su ${state.total}",
                "${state.total} 問中 ${state.correct} 問正解",
            ), style = MaterialTheme.typography.titleLarge, color = Amber)
            Text(
                if (state.points >= 0) tr(
                    "+${state.points} puntos",
                    "+${state.points} points",
                    "+${state.points} points",
                    "+${state.points} Punkte",
                    "+${state.points} punti",
                    "+${state.points} 点",
                ) else tr(
                    "${state.points} puntos",
                    "${state.points} points",
                    "${state.points} points",
                    "${state.points} Punkte",
                    "${state.points} punti",
                    "${state.points} 点",
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    BigButton(tr(
        "Otra ronda",
        "Another round",
        "Encore une manche",
        "Noch eine Runde",
        "Un altro giro",
        "もう 1 ラウンド",
    ), onAgain, Modifier.fillMaxWidth(), ButtonStyle.Orange, Icons.Rounded.Refresh)
    BigButton(tr(
        "Elegir categoría",
        "Choose category",
        "Choisir une catégorie",
        "Kategorie wählen",
        "Scegli la categoria",
        "カテゴリを選ぶ",
    ), onMenu, Modifier.fillMaxWidth(), ButtonStyle.Soft)
}
