package com.wakeagenda.app.morning

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.weather.Place
import com.wakeagenda.app.weather.WeatherResult
import com.wakeagenda.app.weather.WeatherService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.domain.model.Recurrence
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

enum class NewsPhase { HIDDEN, ASKING, LOADING, READING, DONE, UNAVAILABLE }

data class MorningUiState(
    val loading: Boolean = true,
    val greeting: String = MorningText.greeting(""),
    val summary: String = "",
    val city: String? = null,
    val weatherCode: Int? = null,
    val tempC: Int? = null,
    val phrase: String? = null,
    /** True si esta alarma es la de lunes a viernes: solo entonces habla la voz. */
    val voiceEnabled: Boolean = false,
    val speaking: Boolean = false,
    val newsPhase: NewsPhase = NewsPhase.HIDDEN,
    val headlines: List<NewsItem> = emptyList(),
    val newsMessage: String? = null,
)

@HiltViewModel
class MorningBriefViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarms: AlarmRepository,
    private val events: EventRepository,
    private val weather: WeatherService,
    private val news: NewsService,
    private val prefs: UserPrefs,
    private val radioPlayer: RadioPlayer,
    private val tvChannelsService: com.wakeagenda.app.tv.TvChannelsService,
    ads: com.wakeagenda.app.ads.AdsManager,
) : ViewModel() {

    val isPremium: StateFlow<Boolean> = ads.premium.isPremium
    private val _tvChannels = MutableStateFlow<com.wakeagenda.app.tv.TvChannelsResult?>(null)
    val tvChannels: StateFlow<com.wakeagenda.app.tv.TvChannelsResult?> = _tvChannels

    fun loadTvChannels() {
        if (_tvChannels.value is com.wakeagenda.app.tv.TvChannelsResult.Ready) return
        _tvChannels.value = null
        viewModelScope.launch { _tvChannels.value = tvChannelsService.load() }
    }

    /** Al ver la TV callan la radio y la voz del resumen. */
    fun onWatchTv() {
        silenceSpeech()
        radioPlayer.stop()
    }


    private val _state = MutableStateFlow(MorningUiState())
    val state: StateFlow<MorningUiState> = _state.asStateFlow()

    private var started = false
    private var speaker: MorningSpeaker? = null
    val voiceOn: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.morningVoice

    /** Calla la voz al momento y pasa a pantalla lo que faltaba por leer (sin cambiar el ajuste de la voz). */
    fun stopVoice() = silenceSpeech()

    private fun silenceSpeech() {
        speechJob?.cancel()
        newsJob?.cancel()
        speaker?.stop()
        _state.update {
            it.copy(
                speaking = false,
                newsPhase = when {
                    it.newsPhase == NewsPhase.READING -> NewsPhase.DONE
                    // Se cortó el saludo antes de preguntar por las noticias: la pregunta pasa a pantalla.
                    it.speaking -> NewsPhase.ASKING
                    else -> it.newsPhase
                },
            )
        }
    }

    val favoriteTv: StateFlow<Set<String>> = prefs.favoriteTv
    val favoriteRadio: StateFlow<Set<String>> = prefs.favoriteRadio
    fun toggleFavoriteTv(name: String) = prefs.toggleFavoriteTv(name)
    fun toggleFavoriteRadio(name: String) = prefs.toggleFavoriteRadio(name)

    val radioState: StateFlow<RadioState> = radioPlayer.state
    val radioStations: List<RadioStation>? get() = RadioStations.forCountry(prefs.homePlace.value?.countryCode)

    /** La radio y la voz del resumen no suenan a la vez: al sintonizar, la voz se calla. */
    fun playRadio(station: RadioStation) {
        silenceSpeech()
        radioPlayer.play(station)
    }

    fun stopRadio() = radioPlayer.stop()
    fun restartRadio() {
        silenceSpeech()
        radioPlayer.restart()
    }

    private var speechJob: Job? = null
    private var newsJob: Job? = null

    init {
        // Otra alarma toma el control: se calla la voz, se paran las noticias y la radio, y el resumen queda listo
        // para empezar de cero cuando se supere el reto de la nueva alarma.
        viewModelScope.launch {
            var seen = com.wakeagenda.app.alarm.RingingState.session.value
            com.wakeagenda.app.alarm.RingingState.session.collect { session ->
                if (session != seen) {
                    seen = session
                    resetForNewAlarm()
                }
            }
        }
    }

    private fun resetForNewAlarm() {
        speechJob?.cancel()
        newsJob?.cancel()
        speaker?.shutdown()
        speaker = null
        radioPlayer.stop()
        started = false
        _state.value = MorningUiState()
    }

    /** Idempotente: se llama al terminar el reto y prepara el resumen del día. */
    fun start(alarmId: Long) {
        if (started) return
        started = true
        viewModelScope.launch {
            val alarm = alarms.getAlarm(alarmId)
            // Voz y noticias en las alarmas programadas entre las 5:00 y las 11:00, sea cual sea el día.
            val weekdayAlarm = alarm != null && MorningText.isMorningWindow(alarm.hour, alarm.minute)
            val name = prefs.name.value
            val home = prefs.homePlace.value
            val today = LocalDate.now()

            var code: Int? = null
            var temp: Int? = null
            if (home != null) {
                val place = Place(home.name, "", "", home.latitude, home.longitude, home.countryCode)
                val result = weather.forecastFor(home.name, today, place, LocalTime.now())
                if (result is WeatherResult.Success) {
                    code = result.forecast.code
                    temp = result.forecast.tempC
                }
            }

            val zone = ZoneId.systemDefault()
            val nowMillis = System.currentTimeMillis()
            val firstEvent = Recurrence.occurrencesOn(events.getUpcoming(nowMillis), today, zone)
                .firstOrNull { it.startMillis >= nowMillis }
            val eventTime = firstEvent?.let { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalTime() }

            val summary = MorningText.summary(home?.name, code, temp, firstEvent?.title, eventTime)
            val phrase = if (weekdayAlarm) MorningText.phraseFor(today) else null
            _state.value = MorningUiState(
                loading = false,
                greeting = MorningText.greeting(name),
                summary = summary,
                city = home?.name,
                weatherCode = code,
                tempC = temp,
                phrase = phrase,
                voiceEnabled = weekdayAlarm,
            )

            if (weekdayAlarm) {
                if (prefs.morningVoice.value) {
                    speakMorning(MorningText.greeting(name), phrase.orEmpty(), summary)
                } else {
                    // Sin voz: el resumen y las noticias se leen en pantalla.
                    _state.update { it.copy(newsPhase = NewsPhase.ASKING) }
                }
            }
        }
    }

    private fun speakMorning(greeting: String, phrase: String, summary: String) {
        speechJob = viewModelScope.launch {
            // Por el canal multimedia, como al leer las noticias desde Inicio: así los botones físicos de volumen la controlan.
            val voice = MorningSpeaker(context, android.media.AudioAttributes.USAGE_MEDIA).also { speaker = it }
            _state.update { it.copy(speaking = true) }
            val spoke = voice.speak("$greeting $phrase") && voice.speak(summary)
            _state.update {
                it.copy(
                    speaking = false,
                    // La pregunta de las noticias aparece siempre en las alarmas de la ventana 5:00-11:00; si no hay voz se lee en pantalla.
                    newsPhase = NewsPhase.ASKING,
                )
            }
            if (spoke) voice.speak(tr(
                "¿Quieres oír las noticias?",
                "Would you like to hear the news?",
                "Aimerais-tu écouter les actualités\u00A0?",
                "Möchtest du die Nachrichten hören?",
                "Vuoi ascoltare le notizie?",
                "ニュースを聞きますか？",
            ))
        }
    }

    fun answerNews(yes: Boolean) {
        if (_state.value.newsPhase != NewsPhase.ASKING) return
        if (!yes) {
            _state.update { it.copy(newsPhase = NewsPhase.HIDDEN) }
            return
        }
        speechJob?.cancel()
        _state.update { it.copy(newsPhase = NewsPhase.LOADING) }
        newsJob = viewModelScope.launch {
            val country = prefs.homePlace.value?.countryCode
            when (val result = news.headlines(country)) {
                is NewsResult.Unavailable -> {
                    _state.update { it.copy(newsPhase = NewsPhase.UNAVAILABLE, newsMessage = result.message) }
                    if (prefs.morningVoice.value) speaker?.speak(result.message)
                }
                is NewsResult.Headlines -> {
                    _state.update { it.copy(newsPhase = NewsPhase.READING, headlines = result.items) }
                    if (prefs.morningVoice.value) {
                        for (headline in result.items) {
                            if (speaker?.speak(headline.spoken, NewsService.headlinesLocale()) != true) break
                        }
                    }
                    _state.update { it.copy(newsPhase = NewsPhase.DONE) }
                }
            }
        }
    }

    override fun onCleared() {
        speechJob?.cancel()
        newsJob?.cancel()
        speaker?.shutdown()
        super.onCleared()
    }
}
