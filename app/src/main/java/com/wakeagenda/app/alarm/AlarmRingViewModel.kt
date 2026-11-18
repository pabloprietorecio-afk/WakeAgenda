package com.wakeagenda.app.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.quiz.AnswerSource
import com.wakeagenda.app.quiz.QuestionHistory
import com.wakeagenda.app.quiz.StatsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class RingUiState(
    val label: String = "",
    val questions: List<Question> = emptyList(),
    val index: Int = 0,
    val selected: Int? = null,
    val finished: Boolean = false,
    /** Reto superado y alarma apagada: se muestra el resumen del día en lugar de cerrar la pantalla. */
    val briefing: Boolean = false,
    /** Aciertos del reto de hoy (cada uno da XP). */
    val correctCount: Int = 0,
) {
    val current: Question? get() = questions.getOrNull(index)
    val total: Int get() = questions.size
}

@HiltViewModel
class AlarmRingViewModel @Inject constructor(
    private val repository: AlarmRepository,
    private val eventRepository: com.wakeagenda.app.domain.repository.EventRepository,
    private val stats: StatsRepository,
    private val history: QuestionHistory,
    private val prefs: com.wakeagenda.app.data.prefs.UserPrefs,
    private val timers: TimerManager,
) : ViewModel() {


    private val _state = MutableStateFlow(RingUiState())
    val state: StateFlow<RingUiState> = _state.asStateFlow()

    private var loadedAlarmId: Long? = null

    init {
        // Si empieza otra alarma mientras esta pantalla sigue abierta (reto a medias, en silencio o en el resumen),
        // la nueva toma el control: se descarta lo anterior y se empieza un reto nuevo. Se observa aquí y no en la
        // pantalla para que funcione también cuando la app está en segundo plano.
        viewModelScope.launch {
            var seen = RingingState.session.value
            RingingState.session.collect { session ->
                if (session != seen) {
                    seen = session
                    RingingState.alarmId.value?.let { restart(it) }
                }
            }
        }
    }

    /** Empieza un reto nuevo para [alarmId] aunque ya hubiera uno cargado. */
    fun restart(alarmId: Long) {
        loadedAlarmId = null
        load(alarmId)
    }

    /** Idempotente: si ya está cargada esa alarma no reinicia el progreso del reto. */
    fun load(alarmId: Long) {
        if (loadedAlarmId == alarmId) return
        loadedAlarmId = alarmId
        // Al azar cada vez que suena, sin repetir lo visto en los últimos días.
        val questions = QuestionGenerator.generateRandom(exclude = history.recentTexts())
        questions.forEach { history.markSeen(it.text) }
        _state.value = RingUiState(questions = questions)
        viewModelScope.launch {
            val label = if (AlarmConstants.isTimerAlarm(alarmId)) {
                timers.titleOf(alarmId)
            } else if (AlarmConstants.isEventAlarm(alarmId)) {
                eventRepository.getEvent(AlarmConstants.eventIdOf(alarmId))?.title.orEmpty()
            } else repository.getAlarm(alarmId)?.label.orEmpty()
            _state.update { it.copy(label = label) }
        }
    }

    /** Cualquier respuesta cuenta: lo importante es leer y pensar, no acertar. */
    fun onAnswer(optionIndex: Int) {
        val s = _state.value
        if (s.selected != null || s.finished || s.current == null) return
        val correct = optionIndex == s.current?.correctIndex
        _state.update { it.copy(selected = optionIndex, correctCount = it.correctCount + if (correct) 1 else 0) }
        s.current?.let { q -> viewModelScope.launch { stats.record(q.category, correct, AnswerSource.ALARM) } }
        viewModelScope.launch {
            delay(FEEDBACK_MILLIS)
            _state.update { st ->
                if (st.index + 1 >= st.total) st.copy(finished = true)
                else st.copy(index = st.index + 1, selected = null)
            }
        }
    }

    fun startBriefing() = _state.update { it.copy(briefing = true) }

    private companion object {
        const val FEEDBACK_MILLIS = 900L
    }
}
