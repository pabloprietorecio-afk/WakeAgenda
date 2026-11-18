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
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Alarm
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

    /** Abierto desde la Agenda: lo que se diga se toma como evento (salvo un aviso claro, «avísame en 5 minutos»). */
    private val preferEvent: Boolean get() = intent?.getBooleanExtra(EXTRA_EVENT, false) == true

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
    }

    private var stage by mutableStateOf<Stage>(Stage.Listening)
    /** Ejemplo principal del bocadillo («avísame en 5 minutos») y otro que cambia en cada apertura. */
    private val example by lazy {
        if (preferEvent) VoicePhrases.eventExamples(LanguageManager.currentOrDefault()).first()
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
                partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { partial = it }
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

    private fun handle(spoken: String) {
        if (VoiceReminderParser.isHelpRequest(spoken)) {
            stage = Stage.Help
            return
        }
        val now = ZonedDateTime.now()
        val language = LanguageManager.currentOrDefault()
        // Desde la Agenda todo es evento, salvo una cuenta atrás («avísame en 15 minutos»).
        val asEvent = VoiceEventParser.wantsEvent(spoken, now, language) ||
            (preferEvent && !VoiceReminderParser.isCountdown(spoken, language))
        if (asEvent) {
            VoiceEventParser.parse(spoken, now, language)?.let {
                stage = Stage.EventDraft(it)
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
            stage = Stage.NotUnderstood(spoken)
            return
        }
        val id = timers.startAt(reminder.at.toInstant().toEpochMilli(), reminder.label)
        WakeWidgets.refreshAll(this)
        stage = Stage.Done(id, reminder)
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
                        Spacer(Modifier.height(10.dp))
                        Text(
                            tr("¿Dudas? Di «¿qué puedo pedir?»", "Not sure? Say «what can I say?»", "Un doute ? Dis «que puis-je dire ?»", "Unsicher? Sag «was kann ich sagen?»", "Dubbi? Di «cosa posso dire?»", "迷ったら「何が言える？」と言ってね"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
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

    /**
     * «¿Qué puedo pedir?»: dos desplegables, «En la alarma» (avisos rápidos) y «En la agenda» (eventos). Solo uno abierto a
     * la vez para que quepa en pantalla; empieza abierto el que toca según desde dónde se abrió el micrófono.
     */
    @Composable
    private fun HelpBubble() {
        val language = LanguageManager.currentOrDefault()
        var open by remember { mutableStateOf(if (preferEvent) HelpSection.AGENDA else HelpSection.ALARM) }
        Bubble {
            Text(
                tr("Esto es lo que puedes pedir", "Here’s what you can say", "Voici ce que tu peux dire", "Das kannst du sagen", "Ecco cosa puoi dire", "こんなふうに言えます"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HelpDropdown(
                    title = tr("En la alarma", "Alarms & reminders", "Alarmes et rappels", "Wecker & Erinnerungen", "Sveglie e promemoria", "アラーム・リマインダー"),
                    icon = Icons.Rounded.Alarm,
                    color = Orange,
                    expanded = open == HelpSection.ALARM,
                    onToggle = { open = if (open == HelpSection.ALARM) HelpSection.NONE else HelpSection.ALARM },
                ) {
                    VoicePhrases.reminderGroups(language).forEach { (title, phrases) -> PhraseGroup(title, phrases, Orange) }
                    Text(
                        tr(
                            "Lo que digas después de la hora («sacar la ropa») será el texto del aviso.",
                            "Whatever you say after the time («take the laundry out») becomes the reminder text.",
                            "Ce que tu dis après l’heure («sortir le linge») devient le texte du rappel.",
                            "Was du nach der Zeit sagst («Wäsche aufhängen»), wird der Text der Erinnerung.",
                            "Quello che dici dopo l’ora («stendere i panni») diventa il testo del promemoria.",
                            "時間のあとに言ったこと（「洗濯物」）が通知の文になります。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HelpDropdown(
                    title = tr("En la agenda", "In the calendar", "Dans l’agenda", "Im Kalender", "In agenda", "予定"),
                    icon = Icons.Rounded.Event,
                    color = com.wakeagenda.app.ui.theme.Blue,
                    expanded = open == HelpSection.AGENDA,
                    onToggle = { open = if (open == HelpSection.AGENDA) HelpSection.NONE else HelpSection.AGENDA },
                ) {
                    PhraseGroup(null, VoicePhrases.eventExamples(language), com.wakeagenda.app.ui.theme.Blue)
                    Text(
                        tr(
                            "Empieza por «apunta» o habla de una cita, una reunión o un día («el viernes», «el 3 de diciembre»). Antes de guardar verás la ficha para revisarla.",
                            "Start with «add» or mention an appointment, a meeting or a day («on Friday», «December 3rd»). You’ll see the event before it’s saved.",
                            "Commence par «note» ou parle d’un rendez-vous, d’une réunion ou d’un jour («vendredi», «le 3 décembre»). Tu verras la fiche avant d’enregistrer.",
                            "Beginne mit «trag ein» oder nenne einen Termin, eine Besprechung oder einen Tag («am Freitag», «am 3. Dezember»). Vor dem Speichern siehst du den Termin.",
                            "Inizia con «segna» o parla di un appuntamento, una riunione o un giorno («venerdì», «il 3 dicembre»). Prima di salvare vedrai la scheda.",
                            "「予定」「会議」や日付（「金曜日」「12月3日」）を言ってね。保存の前に内容を確認できます。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), filled = false, modifier = Modifier.weight(1f)) { finish() }
                BubbleButton(tr("Hablar", "Speak", "Parler", "Sprechen", "Parla", "話す"), filled = true, modifier = Modifier.weight(1f)) { listen() }
            }
        }
    }

    private enum class HelpSection { NONE, ALARM, AGENDA }

    /** Cabecera grande y tocable con icono, título y flecha que gira; debajo, su contenido al abrirse. */
    @Composable
    private fun HelpDropdown(
        title: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        color: Color,
        expanded: Boolean,
        onToggle: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        val arrow by androidx.compose.animation.core.animateFloatAsState(if (expanded) 180f else 0f, label = "helpArrow")
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = color.copy(alpha = if (expanded) 0.12f else 0.08f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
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
                        Modifier.padding(start = 16.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { content() }
                }
            }
        }
    }

    @Composable
    private fun PhraseGroup(title: String?, phrases: List<String>, color: Color) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = color)
            }
            phrases.forEach { p ->
                Text(
                    "«$p»",
                    style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurface,
                )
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

        /**
         * Abre «Avísame por voz» (desde la app, el widget o los ajustes rápidos). Con [event] (micrófono de la Agenda)
         * lo dictado se toma como evento de la agenda.
         */
        fun intent(context: Context, event: Boolean = false): Intent =
            Intent(context, VoiceCommandActivity::class.java)
                .setData(Uri.parse(if (event) "wakeagenda://voice/event" else "wakeagenda://voice"))
                .putExtra(EXTRA_EVENT, event)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    }
}
