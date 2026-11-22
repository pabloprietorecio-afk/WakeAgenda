package com.wakeagenda.app.voice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.StickyNote2
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.alarm.QuickTime
import com.wakeagenda.app.alarm.TimerManager
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeDeep
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.widget.WakeWidgets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import javax.inject.Inject

/**
 * «Avísame por voz»: ventana translúcida que abre el dictado del móvil y crea un aviso con lo que se diga
 * («avísame en 5 minutos», «a las 18:30 llamar a mamá»). Se abre desde el micrófono de la pantalla de inicio de la
 * app, desde el widget «Próxima alarma» y desde el botón de los ajustes rápidos. Mientras se escucha, un bocadillo
 * semitransparente enseña un ejemplo de lo que se puede decir y, al hablar, lo que se va entendiendo.
 *
 * Escucha con [android.speech.SpeechRecognizer] (sin la ventana de Google encima). Necesita permiso de micrófono; si
 * el usuario no lo da, o el reconocedor falla, se usa la ventana de voz de Google como plan B.
 *
 * El aviso es un temporizador con el texto dictado: suena por el mismo camino que una alarma y se puede pausar o
 * borrar desde la lista de temporizadores.
 */
@AndroidEntryPoint
class VoiceCommandActivity : ComponentActivity() {

    @Inject lateinit var timers: TimerManager
    @Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs
    @Inject lateinit var saveEvent: com.wakeagenda.app.domain.usecase.SaveEventUseCase
    @Inject lateinit var deleteEvent: com.wakeagenda.app.domain.usecase.DeleteEventUseCase
    @Inject lateinit var calendarSource: com.wakeagenda.app.calendar.DeviceCalendarSource
    @Inject lateinit var calendarWriter: com.wakeagenda.app.calendar.DeviceCalendarWriter
    @Inject lateinit var alarmRepository: com.wakeagenda.app.domain.repository.AlarmRepository
    @Inject lateinit var saveAlarm: com.wakeagenda.app.domain.usecase.SaveAlarmUseCase
    @Inject lateinit var deleteAlarm: com.wakeagenda.app.domain.usecase.DeleteAlarmUseCase
    @Inject lateinit var setAlarmEnabled: com.wakeagenda.app.domain.usecase.SetAlarmEnabledUseCase
    @Inject lateinit var eventRepository: com.wakeagenda.app.domain.repository.EventRepository
    @Inject lateinit var radioPlayer: com.wakeagenda.app.morning.RadioPlayer
    @Inject lateinit var premium: com.wakeagenda.app.ads.PremiumManager
    @Inject lateinit var assistantConfig: com.wakeagenda.app.assistant.AssistantConfig
    @Inject lateinit var notesRepository: com.wakeagenda.app.notes.NotesRepository
    @Inject lateinit var podcastPlayer: com.wakeagenda.app.podcast.PodcastPlayer

    /** Abierto desde la Agenda: lo que se diga se toma como evento (salvo un aviso claro, «avísame en 5 minutos»). */
    private val preferEvent: Boolean get() = intent?.getBooleanExtra(EXTRA_EVENT, false) == true

    /** Abierto desde la pantalla de Notas: todo es nota salvo que diga cuándo (entonces va a la agenda). */
    private val preferNote: Boolean get() = intent?.getBooleanExtra(EXTRA_NOTE, false) == true

    /** Abierto por el asistente IA («Pídeme lo que quieras»): solo escucha y devuelve el texto, sin interpretarlo aquí. */
    private val captureOnly: Boolean get() = intent?.getBooleanExtra(EXTRA_CAPTURE, false) == true

    private sealed interface Stage {
        data object Listening : Stage
        data class Done(val timerId: Long, val reminder: VoiceReminder) : Stage
        data class NotUnderstood(val heard: String) : Stage
        data object NoRecognizer : Stage
        /** Se abrió el micrófono pero no se oyó nada. */
        data object NotHeard : Stage
        /** Lista de todo lo que se puede decir («¿qué puedo pedir?»). */
        data object Help : Stage
        /** Evento entendido, pendiente de «Guardar» o «Editar». */
        data class EventDraft(val event: VoiceEvent) : Stage
        /** Evento ya guardado en la agenda. */
        data class EventSaved(val id: Long, val event: VoiceEvent) : Stage
        /** Alarma de verdad guardada («despiértame mañana a las 7»). */
        data class AlarmSaved(val alarm: com.wakeagenda.app.domain.model.Alarm) : Stage
        /** Alarmas borradas, desactivadas o activadas; [before] es como estaban (para «Deshacer»). */
        data class AlarmsChanged(val op: AlarmOp, val before: List<com.wakeagenda.app.domain.model.Alarm>) : Stage
        /** Suena la emisora [station]. */
        data class RadioOn(val station: String) : Stage
        /** Nota sin fecha guardada («apunta comprar pilas»). */
        data class NoteSaved(val note: com.wakeagenda.app.notes.Note) : Stage
        /** Aviso sencillo: hecho, información o función Premium. */
        data class Message(val kind: MessageKind, val title: String, val text: String = "") : Stage
    }

    private enum class MessageKind { DONE, INFO, PREMIUM }

    private var stage by mutableStateOf<Stage>(Stage.Listening)
    /** Ejemplo principal del bocadillo («avísame en 5 minutos») y otro que cambia en cada apertura. */
    private val example by lazy {
        if (preferNote) VoicePhrases.noteExamples(LanguageManager.currentOrDefault()).first()
        else if (preferEvent) VoicePhrases.eventExamples(LanguageManager.currentOrDefault()).first()
        else VoicePhrases.examples(LanguageManager.currentOrDefault()).first()
    }
    private val otherExample by lazy { VoicePhrases.examples(LanguageManager.currentOrDefault()).drop(1).random() }

    /** Nivel de voz (0..1) para animar el micrófono, y lo que se va entendiendo mientras se habla. */
    private var level by androidx.compose.runtime.mutableFloatStateOf(0f)
    private var partial by mutableStateOf("")
    private var speech: android.speech.SpeechRecognizer? = null
    private var busyRetried = false

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Sin permiso de micrófono se usa la ventana de voz de Google (que no lo necesita).
        if (granted) listenInApp() else listenWithSystemDialog()
    }

    private val recognizer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        } else null
        if (spoken.isNullOrEmpty()) {
            // Atrás o silencio: no se crea nada y se vuelve a donde se estaba.
            finish()
            return@registerForActivityResult
        }
        handle(spoken)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                VoiceScreen()
            }
        }
        // Cristal esmerilado: lo que hay detrás (inicio o la app) se ve desenfocado tras el bocadillo.
        if (windowManager.isCrossWindowBlurEnabled) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = BLUR_RADIUS }
        }
        if (savedInstanceState == null) listen()
    }

    override fun onStop() {
        super.onStop()
        // Si el usuario se va a otra app mientras escuchamos, se deja de escuchar y se cierra sin crear nada.
        if (stage == Stage.Listening && speech != null) {
            stopSpeech()
            finish()
        }
    }

    override fun onDestroy() {
        stopSpeech()
        super.onDestroy()
    }

    /** Escucha con la pantalla propia si se puede; si no, con la ventana de voz de Google. */
    private fun listen() {
        stage = Stage.Listening
        partial = ""
        level = 0f
        val available = android.speech.SpeechRecognizer.isRecognitionAvailable(this)
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        when {
            !available -> listenWithSystemDialog()
            granted -> listenInApp()
            else -> micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    /** Reconocimiento sin ventana de Google: el bocadillo de WakeAgenda se ve entero y el texto aparece en directo. */
    private fun listenInApp() {
        stopSpeech()
        val recognizer = try {
            android.speech.SpeechRecognizer.createSpeechRecognizer(this)
        } catch (e: Exception) {
            listenWithSystemDialog()
            return
        }
        speech = recognizer
        recognizer.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                // El nivel llega entre −2 y 10 dB aprox.; se suaviza para que el micrófono no tiemble.
                val target = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                level = level * 0.6f + target * 0.4f
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { level = 0f }
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                // Lo que se va oyendo, con los números en cifras («cuarenta y cinco» → «45»).
                partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?.let { partial = com.wakeagenda.app.ui.components.SpokenNumbers.toDigits(it) }
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: partial.trim()
                stopSpeech()
                if (text.isEmpty()) stage = Stage.NotHeard else handle(text)
            }

            override fun onError(error: Int) {
                val heard = partial.trim()
                stopSpeech()
                when (error) {
                    android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                    android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        if (heard.isNotEmpty()) handle(heard) else stage = Stage.NotHeard
                    android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        // Otro dictado acababa de cerrarse: un segundo intento suele bastar.
                        if (!busyRetried) {
                            busyRetried = true
                            window.decorView.postDelayed({ listenInApp() }, 400)
                        } else listenWithSystemDialog()
                    else -> listenWithSystemDialog()
                }
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, appLocale().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            if (preferNote) {
                // Una nota se dicta con pausas («… punto y aparte …»): se espera algo más antes de dar por acabado.
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4_000L)
            }
        }
        recognizer.startListening(intent)
    }

    /** «Ya he terminado de hablar»: tocar el micrófono corta la escucha y se procesa lo dicho. */
    private fun finishSpeaking() {
        speech?.stopListening()
    }

    private fun stopSpeech() {
        speech?.let {
            it.cancel()
            it.destroy()
        }
        speech = null
        level = 0f
    }

    /** Plan B: la ventana de voz de Google (sin permiso de micrófono, o si el reconocedor propio falla). */
    private fun listenWithSystemDialog() {
        stage = Stage.Listening
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, appLocale().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PROMPT, tr("Habla ahora", "Speak now", "Parle maintenant", "Sprich jetzt", "Parla ora", "話してください"))
        }
        try {
            recognizer.launch(intent)
        } catch (e: ActivityNotFoundException) {
            stage = Stage.NoRecognizer
        }
    }

    private fun handle(heard: String) {
        if (captureOnly) {
            setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_SPOKEN, heard))
            finish()
            return
        }
        if (VoiceReminderParser.isHelpRequest(heard)) {
            stage = Stage.Help
            return
        }
        val now = ZonedDateTime.now()
        val language = LanguageManager.currentOrDefault()
        // Notas: «nota…», «apunta…» sin fecha van a notas; con fecha siguen a la agenda (gana la fecha).
        val spoken = when (val d = VoiceNoteParser.decide(heard, now, language, fromNotes = preferNote)) {
            NoteDecision.OpenNotes -> {
                openNotes()
                return
            }
            is NoteDecision.Save -> {
                saveNote(d.text)
                return
            }
            is NoteDecision.Continue -> d.spoken
        }
        // Alarmas, radio, TV, noticias, tiempo, Trivial y mapas.
        VoiceCommands.parse(spoken, now, language, radioCatalog().map { it.name })?.let {
            execute(it)
            return
        }
        // «¿Qué día cae Pascua?», «¿cuándo es el eclipse?»: una pregunta no se apunta como evento ni como aviso.
        if (VoiceEventParser.isQuestion(spoken)) {
            if (askAssistant(spoken)) return
            searchGoogle(com.wakeagenda.app.ui.components.SpokenNumbers.toDigits(spoken.trim().trim('¿', '¡', '?', '!', ' ')))
            return
        }
        // Desde la Agenda todo es evento, salvo una cuenta atrás («avísame en 15 minutos»).
        val asEvent = VoiceEventParser.wantsEvent(spoken, now, language) ||
            (preferEvent && !VoiceReminderParser.isCountdown(spoken, language))
        if (asEvent) {
            VoiceEventParser.parse(spoken, now, language)?.let {
                stage = Stage.EventDraft(it)
                return
            }
            // Algo de la agenda sin decir cuándo («añade a la agenda llamar a Luis»): sin fecha no va a la agenda, va a notas.
            if (!VoiceEventParser.mentionsWhen(spoken, now, language)) {
                saveNote(VoiceNoteParser.noteText(spoken, language))
                return
            }
        }
        val reminder = VoiceReminderParser.parse(spoken, now, language)
        if (reminder == null) {
            // Sin aviso posible, quizá sea un evento sin palabras de agenda («el sábado todo el día excursión»).
            VoiceEventParser.parse(spoken, now, language)?.let {
                stage = Stage.EventDraft(it)
                return
            }
            // Lo que la app no sabe hacer por sí misma va al asistente IA si está disponible.
            if (askAssistant(spoken)) return
            // Una pregunta que la app no sabe contestar va directa a Google; lo demás, «No te he entendido».
            if (looksLikeQuestion(spoken)) searchGoogle(com.wakeagenda.app.ui.components.SpokenNumbers.toDigits(spoken.trim().trim('¿', '¡', '?', '!', ' ')))
            else stage = Stage.NotUnderstood(com.wakeagenda.app.ui.components.SpokenNumbers.toDigits(spoken))
            return
        }
        val id = timers.startAt(reminder.at.toInstant().toEpochMilli(), reminder.label)
        WakeWidgets.refreshAll(this)
        stage = Stage.Done(id, reminder)
    }

    // ---------- Notas ----------

    /** Guarda [text] como nota y lo dice («Apuntado en notas»). Sin texto («nueva nota»), abre la pantalla de notas. */
    private fun saveNote(text: String) {
        if (text.isBlank()) {
            openNotes()
            return
        }
        lifecycleScope.launch {
            val note = notesRepository.add(text)
            stage = Stage.NoteSaved(note)
        }
    }

    private fun undoNote(note: com.wakeagenda.app.notes.Note) {
        lifecycleScope.launch {
            notesRepository.delete(note.id)
            finish()
        }
    }

    private fun openNotes() {
        startActivity(com.wakeagenda.app.widget.WidgetLinks.open(this, com.wakeagenda.app.widget.WidgetLinks.NOTES))
        finish()
    }

    // ---------- Órdenes: alarmas, radio, TV, noticias, tiempo y mapas ----------

    /** Emisoras que se pueden pedir por su nombre: favoritas, las del país de casa y el resto del catálogo. */
    private fun radioCatalog(): List<com.wakeagenda.app.morning.RadioStation> =
        (radioPlayer.favoriteStations() +
            com.wakeagenda.app.morning.RadioStations.forCountry(userPrefs.homePlace.value?.countryCode).orEmpty() +
            com.wakeagenda.app.morning.RadioStations.everywhere()).distinctBy { it.name }

    private fun execute(command: VoiceCommand) {
        when (command) {
            is VoiceCommand.SetAlarm -> createAlarm(command)
            is VoiceCommand.ChangeAlarm -> changeAlarms(command)
            is VoiceCommand.PlayRadio -> playRadio(command.station)
            VoiceCommand.StopRadio -> {
                radioPlayer.stop()
                stage = Stage.Message(MessageKind.DONE, tr("Radio apagada", "Radio off", "Radio arrêtée", "Radio aus", "Radio spenta", "ラジオを止めました"))
            }
            is VoiceCommand.WatchTv -> openPopup(com.wakeagenda.app.widget.WidgetLinks.TV) {
                command.channel?.let { ch -> putExtra(com.wakeagenda.app.widget.WidgetLinks.EXTRA_TV_CHANNEL, ch) }
            }
            VoiceCommand.News -> openPopup(com.wakeagenda.app.widget.WidgetLinks.NEWS)
            is VoiceCommand.Podcast -> openPopup(com.wakeagenda.app.widget.WidgetLinks.PODCAST) {
                command.query?.let { q -> putExtra(com.wakeagenda.app.widget.WidgetLinks.EXTRA_PODCAST_QUERY, q) }
            }
            VoiceCommand.StopPodcast -> {
                podcastPlayer.stop()
                stage = Stage.Message(MessageKind.DONE, tr("Pódcast parado", "Podcast stopped", "Podcast arrêté", "Podcast gestoppt", "Podcast fermato", "ポッドキャストを止めました"))
            }
            VoiceCommand.Weather -> openPopup(com.wakeagenda.app.widget.WidgetLinks.WEATHER)
            VoiceCommand.Trivia -> {
                startActivity(com.wakeagenda.app.widget.WidgetLinks.open(this, com.wakeagenda.app.widget.WidgetLinks.TRIVIA))
                finish()
            }
            is VoiceCommand.SearchPlaces -> searchPlaces(command.query)
            is VoiceCommand.Navigate -> navigateTo(com.wakeagenda.app.ui.components.NavDestination(command.destination, null, null))
            VoiceCommand.NavigateNextEvent -> navigateToNextEvent()
            is VoiceCommand.WebSearch -> if (!askAssistant(command.query)) searchGoogle(command.query)
            is VoiceCommand.OpenMapsApp -> {
                val pkg = if (command.app == MapsApp.WAZE) com.wakeagenda.app.ui.components.NavigationApps.WAZE
                else com.wakeagenda.app.ui.components.NavigationApps.GOOGLE_MAPS
                val installed = pkg in com.wakeagenda.app.ui.components.NavigationApps.installedPackages(this)
                if (!installed && command.app == MapsApp.WAZE) {
                    stage = Stage.Message(
                        MessageKind.INFO,
                        tr("Waze no está instalado", "Waze isn’t installed", "Waze n’est pas installé", "Waze ist nicht installiert", "Waze non è installato", "Waze がインストールされていません"),
                        tr("Puedes instalarlo desde Google Play.", "You can install it from Google Play.", "Tu peux l’installer depuis Google Play.", "Du kannst es bei Google Play installieren.", "Puoi installarlo da Google Play.", "Google Play からインストールできます。"),
                    )
                } else {
                    com.wakeagenda.app.ui.components.NavigationApps.openApp(this, pkg.takeIf { installed })
                    finish()
                }
            }
        }
    }

    /** Ventana de noticias, radio, TV o tiempo sobre lo que haya en pantalla (la misma que la de los widgets). */
    private fun openPopup(target: String, extra: Intent.() -> Unit = {}) {
        startActivity(com.wakeagenda.app.widget.WidgetLinks.popup(this, target).apply(extra))
        finish()
    }

    private fun createAlarm(c: VoiceCommand.SetAlarm) {
        val mode = when (c.repeat) {
            AlarmRepeat.ONCE -> com.wakeagenda.app.domain.model.RepeatMode.ONCE
            AlarmRepeat.DAILY -> com.wakeagenda.app.domain.model.RepeatMode.DAILY
            AlarmRepeat.WEEKDAYS -> com.wakeagenda.app.domain.model.RepeatMode.WEEKDAYS
            AlarmRepeat.WEEKENDS -> com.wakeagenda.app.domain.model.RepeatMode.WEEKENDS
            AlarmRepeat.CUSTOM -> com.wakeagenda.app.domain.model.RepeatMode.CUSTOM
            AlarmRepeat.EVERY -> com.wakeagenda.app.domain.model.RepeatMode.EVERY
        }
        // «Cada 2 semanas» se guarda como semanas (así se ve en la alarma); «cada 3 días», como días.
        val weekly = c.repeat == AlarmRepeat.EVERY && c.everyDays % 7 == 0
        val every = if (weekly) c.everyDays / 7 else c.everyDays
        val alarm = com.wakeagenda.app.domain.model.Alarm(
            hour = c.hour,
            minute = c.minute,
            label = c.label,
            repeatMode = mode,
            customDaysMask = c.daysMask,
            dateEpochDay = c.date?.toEpochDay(),
            repeatUnit = when {
                c.repeat != AlarmRepeat.EVERY -> com.wakeagenda.app.domain.model.EventRepeat.NONE
                weekly -> com.wakeagenda.app.domain.model.EventRepeat.WEEKLY
                else -> com.wakeagenda.app.domain.model.EventRepeat.DAILY
            },
            repeatEvery = if (c.repeat == AlarmRepeat.EVERY) every.coerceIn(1, com.wakeagenda.app.domain.model.Recurrence.MAX_EVERY) else 1,
        )
        lifecycleScope.launch {
            val id = saveAlarm(alarm)
            WakeWidgets.refreshAll(this@VoiceCommandActivity)
            stage = Stage.AlarmSaved(alarm.copy(id = id))
        }
    }

    private fun undoAlarm(alarm: com.wakeagenda.app.domain.model.Alarm) {
        lifecycleScope.launch {
            deleteAlarm(alarm.id)
            WakeWidgets.refreshAll(this@VoiceCommandActivity)
            finish()
        }
    }

    /** «Borra la alarma de las 7», «desactiva todas las alarmas». «A las 7» vale para las 7:00 y las 19:00. */
    private fun changeAlarms(c: VoiceCommand.ChangeAlarm) {
        lifecycleScope.launch {
            val alarms = alarmRepository.observeAlarms().first()
            if (!c.all && c.hour == null) {
                stage = Stage.Message(
                    MessageKind.INFO,
                    tr("¿Qué alarma?", "Which alarm?", "Quelle alarme ?", "Welcher Wecker?", "Quale sveglia?", "どのアラーム？"),
                    tr("Di también la hora, por ejemplo «borra la alarma de las 7».", "Say the time too, e.g. “delete the alarm at 7”.", "Dis aussi l’heure, par ex. «supprime l’alarme de 7h».", "Sag auch die Uhrzeit, z. B. „lösche den Wecker um 7 Uhr“.", "Di anche l’ora, ad es. «cancella la sveglia delle 7».", "時間も言ってね（例：「7時のアラームを消して」）。"),
                )
                return@launch
            }
            val targets = when {
                c.all -> when (c.op) {
                    AlarmOp.DISABLE -> alarms.filter { it.enabled }
                    AlarmOp.ENABLE -> alarms.filter { !it.enabled }
                    AlarmOp.DELETE -> alarms
                }
                else -> {
                    val sameMinute = alarms.filter { it.minute == c.minute }
                    sameMinute.filter { it.hour == c.hour }.ifEmpty {
                        sameMinute.filter { it.hour == (c.hour!! + 12) % 24 }
                    }
                }
            }
            if (targets.isEmpty()) {
                val time = if (c.hour != null) String.format(java.util.Locale.ROOT, "%02d:%02d", c.hour, c.minute ?: 0) else ""
                stage = Stage.Message(
                    MessageKind.INFO,
                    if (c.all) tr("No hay alarmas que cambiar", "No alarms to change", "Aucune alarme à modifier", "Keine Wecker zu ändern", "Nessuna sveglia da cambiare", "変更するアラームはありません")
                    else tr("No hay ninguna alarma a las $time", "There’s no alarm at $time", "Aucune alarme à $time", "Kein Wecker um $time", "Nessuna sveglia alle $time", "${time}のアラームはありません"),
                )
                return@launch
            }
            targets.forEach { a ->
                when (c.op) {
                    AlarmOp.DELETE -> deleteAlarm(a.id)
                    AlarmOp.DISABLE -> setAlarmEnabled(a, false)
                    AlarmOp.ENABLE -> setAlarmEnabled(a, true)
                }
            }
            WakeWidgets.refreshAll(this@VoiceCommandActivity)
            stage = Stage.AlarmsChanged(c.op, targets)
        }
    }

    private fun undoAlarmChange(s: Stage.AlarmsChanged) {
        lifecycleScope.launch {
            s.before.forEach { a ->
                if (s.op == AlarmOp.DELETE) saveAlarm(a) else setAlarmEnabled(a, a.enabled)
            }
            WakeWidgets.refreshAll(this@VoiceCommandActivity)
            finish()
        }
    }

    /** «Pon la Cadena SER» o, sin emisora, la última que sonó (o la primera favorita). */
    private fun playRadio(name: String?) {
        val catalog = radioCatalog()
        val station = name?.let { n -> catalog.firstOrNull { it.name == n } }
            ?: radioPlayer.lastStation()
            ?: radioPlayer.favoriteStations().firstOrNull()
        if (station == null) {
            openPopup(com.wakeagenda.app.widget.WidgetLinks.RADIO)
            return
        }
        if (!com.wakeagenda.app.morning.RadioLibrary.isAllowed(station, premium.isPremium.value)) {
            stage = Stage.Message(
                MessageKind.PREMIUM,
                station.name,
                tr(
                    "Las emisoras internacionales son una función Premium.",
                    "International stations are a Premium feature.",
                    "Les stations internationales sont une fonction Premium.",
                    "Internationale Sender sind eine Premium-Funktion.",
                    "Le stazioni internazionali sono una funzione Premium.",
                    "海外のラジオ局は Premium の機能です。",
                ),
            )
            return
        }
        radioPlayer.play(station)
        stage = Stage.RadioOn(station.name)
    }

    /** Busca sitios cerca en Google Maps (o en la app de mapas que haya; sin ninguna, en la web). */
    private fun searchPlaces(query: String) {
        val nav = com.wakeagenda.app.ui.components.NavigationApps
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val attempts = listOf(
            Intent(geo).setPackage(nav.GOOGLE_MAPS),
            geo,
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query))),
        )
        for (intent in attempts) {
            try {
                startActivity(intent)
                finish()
                return
            } catch (e: ActivityNotFoundException) {
                // Siguiente opción.
            }
        }
        finish()
    }

    /** Manda lo dicho al asistente IA (si hay servidor o clave de prueba) y cierra esta ventana. `false` si no está disponible. */
    private fun askAssistant(text: String): Boolean {
        if (!assistantConfig.isAvailable) return false
        startActivity(com.wakeagenda.app.assistant.AssistantActivity.intent(this, text.trim()))
        finish()
        return true
    }

    /** Lo que la app no sabe responder, a Google: su app si está; si no, el navegador. */
    private fun searchGoogle(query: String) {
        val attempts = listOf(
            Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))),
        )
        for (intent in attempts) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
                return
            } catch (e: ActivityNotFoundException) {
                // Siguiente opción.
            }
        }
        finish()
    }

    /** «¿Cuándo…?», «¿qué…?», «who…», «wie…»: una pregunta que la app no entiende se busca directamente en Google. */
    private fun looksLikeQuestion(text: String): Boolean {
        val t = VoiceReminderParser.normalize(text.trim())
        return t.startsWith("¿") || t.endsWith("?") || Regex(
            """^(?:que|cual|cuales|quien|quienes|cuando|donde|como|cuanto|cuanta|cuantos|cuantas|por\s+que|""" +
                """what|when|where|who|how|why|which|is|are|does|do|can|""" +
                """qu'est|quand|ou|qui|comment|combien|pourquoi|quel|quelle|""" +
                """was|wann|wo|wer|wie|warum|welche|""" +
                """cosa|quando|dove|chi|come|quanto|perche|quale)(?![\p{L}])""",
        ).containsMatchIn(t) || Regex("""(?:か|の)？?$""").containsMatchIn(t)
    }

    private fun navigateTo(destination: com.wakeagenda.app.ui.components.NavDestination) {
        val nav = com.wakeagenda.app.ui.components.NavigationApps
        nav.open(this, nav.installedPackages(this).firstOrNull(), destination)
        finish()
    }

    /** «¿Cómo llego a mi próxima cita?»: la próxima cita que tenga dirección. */
    private fun navigateToNextEvent() {
        lifecycleScope.launch {
            val next = eventRepository.getUpcoming(System.currentTimeMillis())
                .filter { it.location.isNotBlank() }
                .minByOrNull { it.startMillis }
            if (next == null) {
                stage = Stage.Message(
                    MessageKind.INFO,
                    tr("No hay próximas citas con dirección", "No upcoming appointments with an address", "Aucun rendez-vous à venir avec une adresse", "Keine anstehenden Termine mit Adresse", "Nessun appuntamento in arrivo con indirizzo", "住所のある予定はありません"),
                    tr("Añade la dirección al evento en la Agenda.", "Add the address to the event in the Calendar.", "Ajoute l’adresse à l’événement dans l’agenda.", "Füge dem Termin im Kalender eine Adresse hinzu.", "Aggiungi l’indirizzo all’evento in agenda.", "予定に住所を追加してください。"),
                )
                return@launch
            }
            navigateTo(com.wakeagenda.app.ui.components.NavDestination(next.location, next.latitude, next.longitude))
        }
    }

    // ---------- Eventos ----------

    private var saving = false

    /** Los calendarios del móvil donde se copia un evento nuevo: los de la última vez o, la primera, todos. */
    private suspend fun calendarIdsForNewEvent(): Set<Long>? {
        if (!calendarWriter.hasWritePermission()) return null
        val list = try {
            calendarSource.calendars().filter { it.writable }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        val ids = list.map { it.id }.toSet()
        val last = userPrefs.lastEventCalendarIds
        val remembered = last?.intersect(ids).orEmpty()
        return if (last == null || (remembered.isEmpty() && last.isNotEmpty())) ids else remembered
    }

    private fun titleOf(event: VoiceEvent): String =
        event.title.ifBlank { tr("Evento", "Event", "Événement", "Termin", "Evento", "予定") }

    private fun saveDraft(event: VoiceEvent) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            val zone = ZoneId.systemDefault()
            val title = titleOf(event)
            val id = saveEvent(
                com.wakeagenda.app.domain.model.Event(
                    title = title,
                    startMillis = com.wakeagenda.app.domain.model.EventStorage.startMillis(event.range, zone),
                    endMillis = com.wakeagenda.app.domain.model.EventStorage.endMillis(event.range, zone),
                    allDay = event.range.allDay,
                    location = event.location,
                    category = com.wakeagenda.app.calendar.CalendarImport.categoryFor(title),
                ),
                calendarIdsForNewEvent(),
            )
            saving = false
            WakeWidgets.refreshAll(this@VoiceCommandActivity)
            stage = Stage.EventSaved(id, event)
        }
    }

    private fun undoEvent(id: Long) {
        lifecycleScope.launch {
            runCatching { deleteEvent(id) }
            WakeWidgets.refreshAll(this@VoiceCommandActivity)
            finish()
        }
    }

    /** «Editar»: el formulario de evento de siempre, ya relleno con lo dictado. Nada se guarda hasta «Guardar evento». */
    private fun editDraft(event: VoiceEvent) {
        val zone = ZoneId.systemDefault()
        val range = event.range
        val begin = if (range.allDay) range.startDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        else range.start.atZone(zone).toInstant().toEpochMilli()
        val end = if (range.allDay) range.endDate.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        else range.end.atZone(zone).toInstant().toEpochMilli()
        startActivity(
            Intent(this, com.wakeagenda.app.agenda.ExternalEventActivity::class.java)
                .setAction(Intent.ACTION_INSERT)
                .setType("vnd.android.cursor.dir/event")
                .putExtra(android.provider.CalendarContract.Events.TITLE, event.title)
                .putExtra(android.provider.CalendarContract.Events.EVENT_LOCATION, event.location)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, end)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, range.allDay)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    private fun undo(timerId: Long) {
        timers.remove(timerId)
        WakeWidgets.refreshAll(this)
        finish()
    }

    // ---------- Interfaz ----------

    @Composable
    private fun VoiceScreen() {
        // Velo suave sobre lo que haya debajo; tocarlo fuera del bocadillo cierra (salvo mientras se escucha).
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.40f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    // Tocar fuera del bocadillo cierra (y, si estaba escuchando, deja de escuchar sin crear nada).
                    stopSpeech()
                    finish()
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.85f))
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "voiceStage",
                ) { s ->
                    when (s) {
                        Stage.Listening -> ListeningBubble()
                        is Stage.Done -> DoneBubble(s)
                        is Stage.NotUnderstood -> NotUnderstoodBubble(s.heard)
                        Stage.NotHeard -> NotUnderstoodBubble("")
                        Stage.Help -> HelpBubble()
                        is Stage.EventDraft -> EventDraftBubble(s.event)
                        is Stage.EventSaved -> EventSavedBubble(s)
                        is Stage.AlarmSaved -> AlarmSavedBubble(s.alarm)
                        is Stage.AlarmsChanged -> AlarmsChangedBubble(s)
                        is Stage.RadioOn -> RadioOnBubble(s.station)
                        is Stage.NoteSaved -> NoteSavedBubble(s.note)
                        is Stage.Message -> MessageBubble(s)
                        Stage.NoRecognizer -> InfoBubble(
                            tr(
                                "Este móvil no tiene reconocimiento de voz.",
                                "This phone has no speech recognition.",
                                "Ce téléphone n’a pas de reconnaissance vocale.",
                                "Dieses Handy hat keine Spracherkennung.",
                                "Questo telefono non ha il riconoscimento vocale.",
                                "このスマホには音声認識がありません。",
                            ),
                        )
                    }
                }
            }
        }
    }

    /** Bocadillo de cómic semitransparente, con el piquito abajo apuntando al cuadro de voz del sistema. */
    @Composable
    private fun Bubble(content: @Composable () -> Unit) {
        val fill = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = fill,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    content()
                }
            }
            Canvas(Modifier.width(34.dp).height(18.dp)) {
                val tail = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width * 0.35f, size.height)
                    close()
                }
                drawPath(tail, fill)
            }
        }
    }

    @Composable
    private fun ListeningBubble() {
        val pulse = rememberInfiniteTransition(label = "micPulse")
        val ring by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1400)), label = "ring")
        val beat by pulse.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "beat")
        // Con la escucha propia el micrófono crece con la voz; con la ventana de Google solo late.
        val voice by androidx.compose.animation.core.animateFloatAsState(level, tween(90), label = "voice")
        val accent = Orange
        val live = partial
        Bubble {
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                // Ondas que salen del micrófono: más grandes y marcadas cuanto más fuerte se habla.
                Canvas(Modifier.fillMaxSize()) {
                    val r0 = size.minDimension * 0.27f
                    val reach = size.minDimension * (0.16f + 0.10f * voice)
                    for (k in 0..2) {
                        val p = (ring + k / 3f) % 1f
                        drawCircle(
                            accent.copy(alpha = (1f - p) * (0.22f + 0.30f * voice)),
                            radius = r0 + p * reach,
                            center = Offset(size.width / 2, size.height / 2),
                        )
                    }
                }
                Box(
                    Modifier
                        .size(66.dp)
                        .graphicsLayer {
                            val sc = beat + 0.18f * voice
                            scaleX = sc; scaleY = sc
                        }
                        .clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(accent, OrangeDeep)))
                        .clickable { finishSpeaking() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = tr("He terminado de hablar", "I’m done speaking", "J’ai fini de parler", "Ich bin fertig", "Ho finito di parlare", "話し終わりました"),
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Te escucho…", "I’m listening…", "Je t’écoute…", "Ich höre zu…", "Ti ascolto…", "聞いています…"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            AnimatedContent(targetState = live.isBlank(), label = "liveText") { empty ->
                if (!empty) {
                    // Lo que se va entendiendo, en directo.
                    Text(
                        "«${partial.replaceFirstChar { it.uppercase() }}»",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            tr("Ejemplo: di", "Example: say", "Exemple : dis", "Beispiel: sag", "Esempio: di", "例：こう言ってね"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "«$example»",
                            style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold),
                            color = accent,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        // «¿Qué puedo pedir?» bien a la vista; tocarlo abre la lista sin tener que decirlo.
                        Surface(
                            onClick = {
                                stopSpeech()
                                stage = Stage.Help
                            },
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = 0.12f),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    rich(
                                        tr(
                                            "¿Dudas? Di **«¿qué puedo pedir?»**",
                                            "Not sure? Say **“what can I say?”**",
                                            "Un doute ? Dis **«\u00A0que puis-je dire\u00A0?\u00A0»**",
                                            "Unsicher? Sag **„Was kann ich sagen?“**",
                                            "Dubbi? Di **«cosa posso dire?»**",
                                            "迷ったら**「何が言える？」**と言ってね",
                                        ),
                                        accent,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun DoneBubble(s: Stage.Done) {
        // Se cierra solo a los pocos segundos si no se toca nada.
        LaunchedEffect(s.timerId) {
            delay(AUTO_CLOSE_MS)
            finish()
        }
        Bubble {
            RoundBadge(Icons.Rounded.Check, com.wakeagenda.app.ui.theme.SuccessGreen)
            Spacer(Modifier.height(10.dp))
            Text(
                whenText(s.reminder.at),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                tr("dentro de ", "in ", "dans ", "in ", "tra ", "") + QuickTime.describe(s.reminder.minutes.coerceAtMost(QuickTime.MAX_MINUTES)) +
                    tr("", "", "", "", "", "後"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (s.reminder.label.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    s.reminder.label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Orange,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "取り消す"), filled = false, modifier = Modifier.weight(1f)) { undo(s.timerId) }
                BubbleButton(tr("Vale", "OK", "OK", "OK", "OK", "OK"), filled = true, modifier = Modifier.weight(1f)) { finish() }
            }
        }
    }

    @Composable
    private fun NotUnderstoodBubble(heard: String) {
        Bubble {
            RoundBadge(Icons.Rounded.QuestionMark, Orange)
            Spacer(Modifier.height(10.dp))
            Text(
                if (heard.isBlank()) tr("No te he oído", "I didn’t hear anything", "Je n’ai rien entendu", "Ich habe nichts gehört", "Non ho sentito nulla", "何も聞こえませんでした")
                else tr("No te he entendido", "I didn’t get that", "Je n’ai pas compris", "Das habe ich nicht verstanden", "Non ho capito", "聞き取れませんでした"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (heard.isNotBlank()) {
                Text(
                    "«$heard»",
                    style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                tr("Prueba con: ", "Try: ", "Essaie : ", "Versuch: ", "Prova: ", "例：") + "«$otherExample»",
                style = MaterialTheme.typography.bodyMedium,
                color = Orange,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Ver frases", "See phrases", "Voir les phrases", "Sätze ansehen", "Vedi frasi", "例を見る"), filled = false, modifier = Modifier.weight(1f)) { stage = Stage.Help }
                BubbleButton(tr("Repetir", "Try again", "Réessayer", "Nochmal", "Riprova", "もう一度"), filled = true, modifier = Modifier.weight(1f)) { listen() }
            }
            // Lo dicho, buscado en Google (por si era una pregunta o algo que la app no hace).
            if (heard.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    onClick = { searchGoogle(heard) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = com.wakeagenda.app.ui.theme.Blue, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tr("Buscar en Google", "Search on Google", "Rechercher sur Google", "Bei Google suchen", "Cerca su Google", "Google で検索"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    /** Ficha del evento entendido: título, cuándo y dónde, con «Editar» y «Guardar». */
    @Composable
    private fun EventDraftBubble(event: VoiceEvent) {
        Bubble {
            RoundBadge(Icons.Rounded.Event, com.wakeagenda.app.ui.theme.Blue)
            Spacer(Modifier.height(10.dp))
            Text(
                tr("¿Lo apunto en la agenda?", "Add it to your calendar?", "Je l’ajoute à l’agenda ?", "In den Kalender eintragen?", "Lo segno in agenda?", "予定に追加しますか？"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            EventSummary(event)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Editar", "Edit", "Modifier", "Bearbeiten", "Modifica", "編集"), filled = false, modifier = Modifier.weight(1f)) { editDraft(event) }
                BubbleButton(tr("Guardar", "Save", "Enregistrer", "Speichern", "Salva", "保存"), filled = true, modifier = Modifier.weight(1f)) { saveDraft(event) }
            }
        }
    }

    /** «Apuntado en notas»: el pósit tal cual quedó, con «Deshacer» y «Ver notas». Se cierra solo. */
    @Composable
    private fun NoteSavedBubble(note: com.wakeagenda.app.notes.Note) {
        LaunchedEffect(note.id) {
            delay(AUTO_CLOSE_MS)
            finish()
        }
        val (accent, icon) = categoryStyle(VoiceCategory.NOTES)
        Bubble {
            RoundBadge(icon, accent)
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Apuntado en notas", "Added to notes", "Ajouté aux notes", "In Notizen gespeichert", "Segnato nelle note", "メモに追加しました"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                tr("Sin fecha, así que no va a la agenda", "No date, so it’s not in the calendar", "Sans date, donc pas dans l’agenda", "Ohne Datum, daher nicht im Kalender", "Senza data, quindi non va in agenda", "日付がないので予定には入れません"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            val c = com.wakeagenda.app.notes.NoteColors.safe(note.color)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 20.dp))
                    .background(Color(com.wakeagenda.app.notes.NoteColors.backgrounds[c]))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    note.text,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(com.wakeagenda.app.notes.NoteColors.INK),
                    maxLines = 6,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "取り消す"), filled = false, modifier = Modifier.weight(1f)) { undoNote(note) }
                BubbleButton(tr("Ver notas", "See notes", "Voir les notes", "Notizen ansehen", "Vedi note", "メモを見る"), filled = true, modifier = Modifier.weight(1f)) { openNotes() }
            }
        }
    }

    @Composable
    private fun EventSavedBubble(s: Stage.EventSaved) {
        LaunchedEffect(s.id) {
            delay(AUTO_CLOSE_MS)
            finish()
        }
        Bubble {
            RoundBadge(Icons.Rounded.Check, com.wakeagenda.app.ui.theme.SuccessGreen)
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Apuntado en la agenda", "Added to your calendar", "Ajouté à l’agenda", "Im Kalender eingetragen", "Segnato in agenda", "予定に追加しました"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            EventSummary(s.event)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "取り消す"), filled = false, modifier = Modifier.weight(1f)) { undoEvent(s.id) }
                BubbleButton(tr("Ver", "View", "Voir", "Ansehen", "Vedi", "見る"), filled = true, modifier = Modifier.weight(1f)) {
                    val zone = ZoneId.systemDefault()
                    startActivity(
                        com.wakeagenda.app.agenda.openEventIntent(
                            this@VoiceCommandActivity, s.id,
                            com.wakeagenda.app.domain.model.EventStorage.startMillis(s.event.range, zone),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    finish()
                }
            }
        }
    }

    /** Título, día y hora («Viernes 20 nov · 10:00 – 11:00») y lugar. */
    @Composable
    private fun EventSummary(event: VoiceEvent) {
        Text(
            titleOf(event),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            whenOf(event),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = com.wakeagenda.app.ui.theme.Blue,
            textAlign = TextAlign.Center,
        )
        if (event.location.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(event.location, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    private fun whenOf(event: VoiceEvent): String {
        val r = event.range
        val today = LocalDate.now()
        val day = when (r.startDate) {
            today -> tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日")
            today.plusDays(1) -> tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani", "明日")
            else -> r.startDate.format(DateTimeFormatter.ofPattern("EEEE d MMM", appLocale()))
                .replaceFirstChar { it.uppercase() }
        }
        if (r.allDay) return day + " · " + tr("todo el día", "all day", "toute la journée", "ganztägig", "tutto il giorno", "終日")
        val f = DateTimeFormatter.ofPattern("HH:mm")
        return "$day · ${r.start.format(f)} – ${r.end.format(f)}"
    }

    /** Color e icono de cada categoría de la ayuda. */
    private fun categoryStyle(c: VoiceCategory): Pair<Color, androidx.compose.ui.graphics.vector.ImageVector> = when (c) {
        VoiceCategory.ALARMS -> Color(0xFFF2994A) to Icons.Rounded.Alarm
        VoiceCategory.REMINDERS -> Color(0xFFE5484D) to Icons.Rounded.Timer
        VoiceCategory.AGENDA -> Color(0xFF3D7BF7) to Icons.Rounded.Event
        VoiceCategory.MEDIA -> Color(0xFF8E5CF7) to Icons.Rounded.Radio
        VoiceCategory.MAPS -> Color(0xFF22A06B) to Icons.Rounded.Map
        VoiceCategory.NOTES -> Color(0xFFE0A100) to Icons.Rounded.StickyNote2
    }

    /**
     * «¿Qué puedo pedir?»: un desplegable por categoría (Alarmas, Avisos, Agenda, Radio y TV, Mapas). Solo uno abierto a
     * la vez (al abrir otro, se cierra el anterior); empieza abierto el que toca según desde dónde se abrió el micrófono.
     * Las palabras clave de cada frase van en negrita y con el color de su categoría.
     */
    @Composable
    private fun HelpBubble() {
        val language = LanguageManager.currentOrDefault()
        val groups = remember(language) { VoicePhrases.help(language) }
        var open by remember { mutableStateOf<VoiceCategory?>(
            when {
                preferNote -> VoiceCategory.NOTES
                preferEvent -> VoiceCategory.AGENDA
                else -> VoiceCategory.ALARMS
            },
        ) }
        Bubble {
            Text(
                rich(
                    tr(
                        "**¿Qué puedo pedir?**",
                        "**What can I say?**",
                        "**Que puis-je dire\u00A0?**",
                        "**Was kann ich sagen?**",
                        "**Cosa posso dire?**",
                        "**何が言える？**",
                    ),
                    MaterialTheme.colorScheme.onSurface,
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                tr("Toca una categoría para ver ejemplos", "Tap a category to see examples", "Touche une catégorie pour voir des exemples", "Tippe auf eine Kategorie für Beispiele", "Tocca una categoria per vedere gli esempi", "カテゴリをタップすると例が見られます"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { group ->
                    val (color, icon) = categoryStyle(group.category)
                    HelpDropdown(
                        title = group.title,
                        subtitle = group.subtitle,
                        icon = icon,
                        color = color,
                        expanded = open == group.category,
                        onToggle = { open = if (open == group.category) null else group.category },
                    ) {
                        group.phrases.forEach { PhrasePill(it, color) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    rich(
                        tr(
                            "Lo que yo no sepa hacer, **lo busco en Google**",
                            "Anything I can’t do, **I’ll search on Google**",
                            "Ce que je ne sais pas faire, **je le cherche sur Google**",
                            "Was ich nicht kann, **suche ich bei Google**",
                            "Quello che non so fare, **lo cerco su Google**",
                            "わからないことは**Google で検索**します",
                        ),
                        MaterialTheme.colorScheme.onSurface,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), filled = false, modifier = Modifier.weight(1f)) { finish() }
                BubbleButton(tr("Hablar", "Speak", "Parler", "Sprechen", "Parla", "話す"), filled = true, modifier = Modifier.weight(1f)) { listen() }
            }
        }
    }

    /** Cabecera grande y tocable: disco de color con icono, título, una línea de explicación y flecha que gira. */
    @Composable
    private fun HelpDropdown(
        title: String,
        subtitle: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        color: Color,
        expanded: Boolean,
        onToggle: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        val arrow by androidx.compose.animation.core.animateFloatAsState(if (expanded) 180f else 0f, label = "helpArrow")
        val tint by androidx.compose.animation.animateColorAsState(
            color.copy(alpha = if (expanded) 0.13f else 0.06f), label = "helpTint",
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = tint,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) tr("Cerrar", "Collapse", "Réduire", "Zuklappen", "Chiudi", "閉じる")
                        else tr("Ver ejemplos", "Show examples", "Voir les exemples", "Beispiele zeigen", "Vedi esempi", "例を見る"),
                        tint = color,
                        modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = arrow },
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = expanded,
                    enter = androidx.compose.animation.expandVertically() + fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically() + fadeOut(),
                ) {
                    Column(
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) { content() }
                }
            }
        }
    }

    /** Una frase de ejemplo en su pastilla, con las palabras clave en negrita y en el color de la categoría. */
    @Composable
    private fun PhrasePill(phrase: String, color: Color) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(10.dp))
                Text(
                    rich("«$phrase»", color),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    /** Texto con `**negritas**`: lo marcado va en negrita y en [accent]. */
    private fun rich(text: String, accent: Color): androidx.compose.ui.text.AnnotatedString =
        androidx.compose.ui.text.buildAnnotatedString {
            text.split("**").forEachIndexed { i, part ->
                if (i % 2 == 1) {
                    withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = accent)) { append(part) }
                } else {
                    append(part)
                }
            }
        }

    // ---------- Bocadillos de las órdenes ----------

    @Composable
    private fun AlarmSavedBubble(alarm: com.wakeagenda.app.domain.model.Alarm) {
        LaunchedEffect(alarm.id) {
            delay(AUTO_CLOSE_MS)
            finish()
        }
        val (color, icon) = categoryStyle(VoiceCategory.ALARMS)
        Bubble {
            RoundBadge(icon, color)
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Alarma puesta", "Alarm set", "Alarme réglée", "Wecker gestellt", "Sveglia impostata", "アラームをセットしました"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                String.format(java.util.Locale.ROOT, "%02d:%02d", alarm.hour, alarm.minute),
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
                Text(
                    alarmWhen(alarm),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = color,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            if (alarm.label.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(alarm.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "取り消す"), filled = false, modifier = Modifier.weight(1f)) { undoAlarm(alarm) }
                BubbleButton(tr("Ver", "View", "Voir", "Ansehen", "Vedi", "見る"), filled = true, modifier = Modifier.weight(1f)) {
                    startActivity(com.wakeagenda.app.widget.WidgetLinks.open(this@VoiceCommandActivity, com.wakeagenda.app.widget.WidgetLinks.alarm(alarm.id)))
                    finish()
                }
            }
        }
    }

    /** «Mañana», «Viernes 20 nov», «Lun a vie», «Lun · Mié», «La próxima vez que lleguen las 7:00 (mañana)». */
    private fun alarmWhen(alarm: com.wakeagenda.app.domain.model.Alarm): String {
        val mode = alarm.repeatMode
        return when (mode) {
            com.wakeagenda.app.domain.model.RepeatMode.ONCE -> {
                val today = LocalDate.now()
                val date = alarm.dateEpochDay?.let(LocalDate::ofEpochDay)
                    ?: if (java.time.LocalTime.now().isBefore(java.time.LocalTime.of(alarm.hour, alarm.minute))) today else today.plusDays(1)
                when (date) {
                    today -> tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日")
                    today.plusDays(1) -> tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani", "明日")
                    else -> date.format(DateTimeFormatter.ofPattern("EEEE d MMM", appLocale())).replaceFirstChar { it.uppercase() }
                }
            }
            com.wakeagenda.app.domain.model.RepeatMode.CUSTOM -> java.time.DayOfWeek.values().toList()
                .filter { com.wakeagenda.app.domain.model.DaysMask.has(alarm.customDaysMask, it) }
                .joinToString(" · ") { it.getDisplayName(TextStyle.SHORT, appLocale()).replaceFirstChar { c -> c.uppercase() } }
            com.wakeagenda.app.domain.model.RepeatMode.EVERY ->
                com.wakeagenda.app.domain.model.Recurrence.everyLabel(alarm.repeatUnit, alarm.repeatEvery)
            else -> mode.label
        }
    }

    @Composable
    private fun AlarmsChangedBubble(s: Stage.AlarmsChanged) {
        LaunchedEffect(s) {
            delay(AUTO_CLOSE_MS)
            finish()
        }
        val (color, icon) = categoryStyle(VoiceCategory.ALARMS)
        val n = s.before.size
        Bubble {
            RoundBadge(icon, if (s.op == AlarmOp.ENABLE) color else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Text(
                when (s.op) {
                    AlarmOp.DELETE -> if (n == 1) tr("Alarma borrada", "Alarm deleted", "Alarme supprimée", "Wecker gelöscht", "Sveglia eliminata", "アラームを削除しました")
                    else tr("$n alarmas borradas", "$n alarms deleted", "$n alarmes supprimées", "$n Wecker gelöscht", "$n sveglie eliminate", "${n} 件のアラームを削除しました")
                    AlarmOp.DISABLE -> if (n == 1) tr("Alarma desactivada", "Alarm turned off", "Alarme désactivée", "Wecker ausgeschaltet", "Sveglia disattivata", "アラームをオフにしました")
                    else tr("$n alarmas desactivadas", "$n alarms turned off", "$n alarmes désactivées", "$n Wecker ausgeschaltet", "$n sveglie disattivate", "${n} 件のアラームをオフにしました")
                    AlarmOp.ENABLE -> if (n == 1) tr("Alarma activada", "Alarm turned on", "Alarme activée", "Wecker eingeschaltet", "Sveglia attivata", "アラームをオンにしました")
                    else tr("$n alarmas activadas", "$n alarms turned on", "$n alarmes activées", "$n Wecker eingeschaltet", "$n sveglie attivate", "${n} 件のアラームをオンにしました")
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                s.before.sortedBy { it.hour * 60 + it.minute }.take(6)
                    .joinToString("  ·  ") { String.format(java.util.Locale.ROOT, "%02d:%02d", it.hour, it.minute) } +
                    if (n > 6) "  …" else "",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = color,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "取り消す"), filled = false, modifier = Modifier.weight(1f)) { undoAlarmChange(s) }
                BubbleButton(tr("Vale", "OK", "OK", "OK", "OK", "OK"), filled = true, modifier = Modifier.weight(1f)) { finish() }
            }
        }
    }

    /** La emisora sonando: barras de ecualizador animadas, su nombre y «Parar». */
    @Composable
    private fun RadioOnBubble(station: String) {
        LaunchedEffect(station) {
            delay(AUTO_CLOSE_MS)
            finish()
        }
        val (color, _) = categoryStyle(VoiceCategory.MEDIA)
        val eq = rememberInfiniteTransition(label = "eq")
        val bars = (0 until 5).map { i ->
            eq.animateFloat(
                0.25f, 1f,
                infiniteRepeatable(tween(380 + i * 90), RepeatMode.Reverse),
                label = "bar$i",
            )
        }
        Bubble {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color))),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(26.dp)) {
                    bars.forEach { h ->
                        Box(
                            Modifier
                                .width(4.dp)
                                .fillMaxHeight(h.value)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Sonando", "Now playing", "En écoute", "Läuft gerade", "In onda", "再生中"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                station,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma", "停止"), filled = false, modifier = Modifier.weight(1f)) {
                    radioPlayer.stop()
                    finish()
                }
                BubbleButton(tr("Vale", "OK", "OK", "OK", "OK", "OK"), filled = true, modifier = Modifier.weight(1f)) { finish() }
            }
        }
    }

    /** Aviso sencillo: hecho (se cierra solo), información o función Premium (con «Hazte Premium»). */
    @Composable
    private fun MessageBubble(s: Stage.Message) {
        if (s.kind == MessageKind.DONE) {
            LaunchedEffect(s) {
                delay(2_200L)
                finish()
            }
        }
        Bubble {
            when (s.kind) {
                MessageKind.DONE -> RoundBadge(Icons.Rounded.Check, com.wakeagenda.app.ui.theme.SuccessGreen)
                MessageKind.INFO -> RoundBadge(Icons.Rounded.Info, com.wakeagenda.app.ui.theme.Blue)
                MessageKind.PREMIUM -> RoundBadge(Icons.Rounded.WorkspacePremium, Color(0xFFD4A017))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                s.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (s.text.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    s.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (s.kind != MessageKind.DONE) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    BubbleButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), filled = s.kind == MessageKind.INFO, modifier = Modifier.weight(1f)) { finish() }
                    if (s.kind == MessageKind.PREMIUM) {
                        BubbleButton(tr("Hazte Premium", "Go Premium", "Passe à Premium", "Premium holen", "Passa a Premium", "Premium にする"), filled = true, modifier = Modifier.weight(1f)) {
                            startActivity(com.wakeagenda.app.widget.WidgetLinks.open(this@VoiceCommandActivity, com.wakeagenda.app.widget.WidgetLinks.PREMIUM))
                            finish()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun InfoBubble(text: String) {
        Bubble {
            Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(14.dp))
            BubbleButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), filled = true, modifier = Modifier.fillMaxWidth()) { finish() }
        }
    }

    @Composable
    private fun RoundBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }

    @Composable
    private fun BubbleButton(text: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            color = if (filled) Orange else MaterialTheme.colorScheme.surfaceVariant,
            modifier = modifier.height(54.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (filled) Color.White else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    /** «Te aviso a las 18:30», «Te aviso mañana a las 09:00», «Te aviso el viernes a las 10:00». */
    private fun whenText(at: ZonedDateTime): String {
        val local = Instant.from(at).atZone(ZoneId.systemDefault())
        val time = local.format(DateTimeFormatter.ofPattern("HH:mm"))
        val today = LocalDate.now()
        return when (local.toLocalDate()) {
            today -> tr("Te aviso a las $time", "I’ll remind you at $time", "Je te préviens à $time", "Ich erinnere dich um $time", "Ti avviso alle $time", "${time}にお知らせします")
            today.plusDays(1) -> tr("Te aviso mañana a las $time", "I’ll remind you tomorrow at $time", "Je te préviens demain à $time", "Ich erinnere dich morgen um $time", "Ti avviso domani alle $time", "明日の${time}にお知らせします")
            else -> {
                val day = local.dayOfWeek.getDisplayName(TextStyle.FULL, appLocale())
                tr("Te aviso el $day a las $time", "I’ll remind you on $day at $time", "Je te préviens $day à $time", "Ich erinnere dich am $day um $time", "Ti avviso $day alle $time", "${day}の${time}にお知らせします")
            }
        }
    }

    companion object {
        private const val AUTO_CLOSE_MS = 4_500L
        private const val BLUR_RADIUS = 48

        private const val EXTRA_EVENT = "voice_event"
        private const val EXTRA_CAPTURE = "voice_capture"
        private const val EXTRA_NOTE = "voice_note"

        /** Texto dicho, en el resultado de [captureIntent]. */
        const val EXTRA_SPOKEN = "voice_spoken"

        /**
         * Abre «Avísame por voz» (desde la app, el widget o los ajustes rápidos). Con [event] (micrófono de la Agenda)
         * lo dictado se toma como evento de la agenda. Con [note] (micrófono de Notas) es una nota salvo que diga cuándo.
         */
        fun intent(context: Context, event: Boolean = false, note: Boolean = false): Intent =
            Intent(context, VoiceCommandActivity::class.java)
                .setData(Uri.parse(if (note) "wakeagenda://voice/note" else if (event) "wakeagenda://voice/event" else "wakeagenda://voice"))
                .putExtra(EXTRA_EVENT, event)
                .putExtra(EXTRA_NOTE, note)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        /**
         * Para el asistente IA: se abre con startActivityForResult, escucha y devuelve lo dicho en [EXTRA_SPOKEN] sin
         * crear nada. Sin FLAG_ACTIVITY_NEW_TASK (si no, el resultado no vuelve a quien lo pidió).
         */
        fun captureIntent(context: Context): Intent =
            Intent(context, VoiceCommandActivity::class.java)
                .setData(Uri.parse("wakeagenda://voice/capture"))
                .putExtra(EXTRA_CAPTURE, true)
    }
}
