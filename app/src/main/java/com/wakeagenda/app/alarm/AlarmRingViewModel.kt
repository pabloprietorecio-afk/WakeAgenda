package com.wakeagenda.app.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.repository.AlarmRepository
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
) {
    val current: Question? get() = questions.getOrNull(index)
    val total: Int get() = questions.size
}

@HiltViewModel
class AlarmRingViewModel @Inject constructor(
    private val repository: AlarmRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RingUiState())
    val state: StateFlow<RingUiState> = _state.asStateFlow()

    private var loadedAlarmId: Long? = null

    /** Idempotente: si ya está cargada esa alarma no reinicia el progreso del reto. */
    fun load(alarmId: Long) {
        if (loadedAlarmId == alarmId) return
        loadedAlarmId = alarmId
        _state.value = RingUiState(questions = QuestionGenerator.generate(LocalDate.now(), alarmId))
        viewModelScope.launch {
            val alarm = repository.getAlarm(alarmId)
            _state.update { it.copy(label = alarm?.label.orEmpty()) }
        }
    }

    /** Cualquier respuesta cuenta: lo importante es leer y pensar, no acertar. */
    fun onAnswer(optionIndex: Int) {
        val s = _state.value
        if (s.selected != null || s.finished || s.current == null) return
        _state.update { it.copy(selected = optionIndex) }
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
