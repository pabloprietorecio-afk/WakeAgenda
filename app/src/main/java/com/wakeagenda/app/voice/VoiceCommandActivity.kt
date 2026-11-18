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
 * semitransparente enseña un ejemplo de lo que se puede decir.
 *
 * El aviso es un temporizador con el texto dictado: suena por el mismo camino que una alarma y se puede pausar o
 * borrar desde la lista de temporizadores. No hace falta permiso de micrófono: el audio lo oye la app de
 * reconocimiento de voz del sistema.
 */
@AndroidEntryPoint
class VoiceCommandActivity : ComponentActivity() {

    @Inject lateinit var timers: TimerManager
    @Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs

    private sealed interface Stage {
        data object Listening : Stage
        data class Done(val timerId: Long, val reminder: VoiceReminder) : Stage
        data class NotUnderstood(val heard: String) : Stage
        data object NoRecognizer : Stage
        /** Lista de todo lo que se puede decir («¿qué puedo pedir?»). */
        data object Help : Stage
    }

    private var stage by mutableStateOf<Stage>(Stage.Listening)
    /** Ejemplo principal del bocadillo («avísame en 5 minutos») y otro que cambia en cada apertura. */
    private val example by lazy { VoicePhrases.examples(LanguageManager.currentOrDefault()).first() }
    private val otherExample by lazy { VoicePhrases.examples(LanguageManager.currentOrDefault()).drop(1).random() }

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
        if (savedInstanceState == null) listen()
    }

    private fun listen() {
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
        val reminder = VoiceReminderParser.parse(spoken, now, LanguageManager.currentOrDefault())
        if (reminder == null) {
            stage = Stage.NotUnderstood(spoken)
            return
        }
        val id = timers.startAt(reminder.at.toInstant().toEpochMilli(), reminder.label)
        WakeWidgets.refreshAll(this)
        stage = Stage.Done(id, reminder)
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
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (stage != Stage.Listening) finish()
                },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 56.dp, start = 22.dp, end = 22.dp),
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
                        Stage.Help -> HelpBubble()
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
        val beat by pulse.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "beat")
        val accent = Orange
        Bubble {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                // Ondas que salen del micrófono mientras escucha.
                Canvas(Modifier.fillMaxSize()) {
                    val r0 = size.minDimension * 0.30f
                    for (k in 0..1) {
                        val p = (ring + k * 0.5f) % 1f
                        drawCircle(accent.copy(alpha = (1f - p) * 0.35f), radius = r0 + p * size.minDimension * 0.22f, center = Offset(size.width / 2, size.height / 2))
                    }
                }
                Box(
                    Modifier
                        .size(60.dp)
                        .graphicsLayer { scaleX = beat; scaleY = beat }
                        .clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(accent, OrangeDeep))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Te escucho…", "I’m listening…", "Je t’écoute…", "Ich höre zu…", "Ti ascolto…", "聞いています…"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                tr("Ejemplo: di", "Example: say", "Exemple : dis", "Beispiel: sag", "Esempio: di", "例：こう言ってね"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "«$example»",
                style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold),
                color = accent,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                tr("¿Dudas? Di «¿qué puedo pedir?»", "Not sure? Say «what can I say?»", "Un doute ? Dis «que puis-je dire ?»", "Unsicher? Sag «was kann ich sagen?»", "Dubbi? Di «cosa posso dire?»", "迷ったら「何が言える？」と言ってね"),
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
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
                tr("No te he entendido", "I didn’t get that", "Je n’ai pas compris", "Das habe ich nicht verstanden", "Non ho capito", "聞き取れませんでした"),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "«$heard»",
                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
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

    /** Todo lo que se puede pedir, por grupos, con un botón para volver a hablar. */
    @Composable
    private fun HelpBubble() {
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
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VoicePhrases.helpGroups(LanguageManager.currentOrDefault()).forEach { (title, phrases) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Orange,
                        )
                        phrases.forEach { p ->
                            Text(
                                "«$p»",
                                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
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
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                BubbleButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), filled = false, modifier = Modifier.weight(1f)) { finish() }
                BubbleButton(tr("Hablar", "Speak", "Parler", "Sprechen", "Parla", "話す"), filled = true, modifier = Modifier.weight(1f)) { listen() }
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

        /** Abre «Avísame por voz» (desde la app, el widget o los ajustes rápidos). */
        fun intent(context: Context): Intent =
            Intent(context, VoiceCommandActivity::class.java)
                .setData(Uri.parse("wakeagenda://voice"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    }
}
