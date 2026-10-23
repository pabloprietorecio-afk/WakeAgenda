package com.wakeagenda.app.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.quiz.AnswerSource
import com.wakeagenda.app.quiz.QuestionHistory
import com.wakeagenda.app.quiz.StatsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import com.wakeagenda.app.tutor.TutorTopics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    /** La ficha del tutor está abierta: no se pasa de pregunta hasta que se cierre. */
    val tutorOpen: Boolean = false,
) {
    val current: Question? get() = questions.getOrNull(index)
    val total: Int get() = questions.size
}

@HiltViewModel
class AlarmRingViewModel @Inject constructor(
    private val repository: AlarmRepository,
    private val stats: StatsRepository,
    private val history: QuestionHistory,
    private val prefs: com.wakeagenda.app.data.prefs.UserPrefs,
) : ViewModel() {

    /** Voz del resumen y las noticias activada o no; se recuerda para las siguientes alarmas. */
    val voiceOn: StateFlow<Boolean> = prefs.morningVoice

    fun toggleVoice() = prefs.setMorningVoice(!prefs.morningVoice.value)


    private val _state = MutableStateFlow(RingUiState())
    val state: StateFlow<RingUiState> = _state.asStateFlow()

    private var loadedAlarmId: Long? = null

    /** Idempotente: si ya está cargada esa alarma no reinicia el progreso del reto. */
    fun load(alarmId: Long) {
        if (loadedAlarmId == alarmId) return
        loadedAlarmId = alarmId
        // Al azar cada vez que suena, sin repetir lo visto en los últimos días.
        val questions = QuestionGenerator.generateRandom(exclude = history.recentTexts())
        questions.forEach { history.markSeen(it.text) }
        _state.value = RingUiState(questions = questions)
        viewModelScope.launch {
            val alarm = repository.getAlarm(alarmId)
            _state.update { it.copy(label = alarm?.label.orEmpty()) }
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
            delay(if (s.current?.let { TutorTopics.candidates(it).isNotEmpty() } == true) FEEDBACK_TUTOR_MILLIS else FEEDBACK_MILLIS)
            _state.first { !it.tutorOpen }
            _state.update { st ->
                if (st.index + 1 >= st.total) st.copy(finished = true)
                else st.copy(index = st.index + 1, selected = null)
            }
        }
    }

    fun setTutorOpen(open: Boolean) = _state.update { it.copy(tutorOpen = open) }

    fun startBriefing() = _state.update { it.copy(briefing = true) }

    private companion object {
        const val FEEDBACK_MILLIS = 900L
        const val FEEDBACK_TUTOR_MILLIS = 3000L
    }
}
