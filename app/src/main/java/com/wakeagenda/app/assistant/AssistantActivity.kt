package com.wakeagenda.app.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.ErrorRed
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.GreenSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.Violet
import com.wakeagenda.app.ui.theme.VioletSoft
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.voice.VoiceCommandActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * «Pídeme lo que quieras»: el asistente IA (docs/ASISTENTE_IA.md). Se escribe o se dicta una petición; Claude contesta
 * (buscando en la web si hace falta) y propone alarmas, eventos, avisos o vigilar una fecha. Cada propuesta sale como una
 * tarjeta y solo se guarda al pulsar «Guardar».
 *
 * Se abre desde Ajustes y, con el micrófono, cuando la app no entiende lo que se dice (en vez de mandarlo a Google).
 */
@AndroidEntryPoint
class AssistantActivity : ComponentActivity() {

    @Inject lateinit var userPrefs: UserPrefs

    private val viewModel: AssistantViewModel by viewModels()

    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringExtra(VoiceCommandActivity.EXTRA_SPOKEN)?.trim().orEmpty()
            if (spoken.isNotEmpty()) viewModel.send(spoken)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                AssistantScreen(
                    viewModel = viewModel,
                    onClose = { finish() },
                    onMic = { voice.launch(VoiceCommandActivity.captureIntent(this)) },
                    onOpenUrl = { openUrl(it) },
                )
            }
        }
        if (savedInstanceState == null) {
            intent?.getStringExtra(EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { viewModel.send(it) }
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            // Sin navegador: nada que hacer.
        }
    }

    companion object {
        private const val EXTRA_TEXT = "assistant_text"

        /** Abre el asistente; con [text] ya lo manda como pregunta. */
        fun intent(context: Context, text: String? = null): Intent =
            Intent(context, AssistantActivity::class.java)
                .putExtra(EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
private fun AssistantScreen(
    viewModel: AssistantViewModel,
    onClose: () -> Unit,
    onMic: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val testKey by viewModel.testKey.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var keyDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val rows = state.items.size + if (state.busy) 1 else 0
    LaunchedEffect(rows) {
        if (rows > 0) listState.animateScrollToItem(rows - 1)
    }
    val submit = {
        val text = input.trim()
        if (text.isNotEmpty() && state.available && !state.busy) {
            viewModel.send(text)
            input = ""
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            ScreenHeader(
                title = tr("Pídeme lo que quieras", "Ask me anything", "Demande-moi ce que tu veux", "Frag mich, was du willst", "Chiedimi quello che vuoi", "何でも聞いてください"),
                subtitle = remainingText(state.remaining)
                    ?: tr("Alarmas, citas, avisos y preguntas", "Alarms, events, reminders and questions", "Alarmes, rendez-vous, rappels et questions", "Wecker, Termine, Erinnerungen und Fragen", "Sveglie, appuntamenti, promemoria e domande", "アラーム・予定・リマインダー・質問"),
                modifier = Modifier.padding(horizontal = 20.dp),
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.canPasteKey) {
                            RoundIcon(Icons.Rounded.Settings, tr("Clave de la API", "API key", "Clé d’API", "API-Schlüssel", "Chiave API", "API キー"), Color.Transparent) { keyDialog = true }
                        }
                        RoundIcon(Icons.Rounded.Close, tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), Color.Transparent, onClick = onClose)
                    }
                },
            )

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.items.isEmpty()) {
                    EmptyState(
                        available = state.available,
                        canPasteKey = state.canPasteKey,
                        onExample = { viewModel.send(it) },
                        onPasteKey = { keyDialog = true },
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.items) { item ->
                            when (item) {
                                is ChatItem.User -> UserBubble(item.text)
                                is ChatItem.Bot -> BotBlock(item, viewModel, onOpenUrl)
                                is ChatItem.Notice -> NoticeBubble(item.text)
                            }
                        }
                        if (state.busy) {
                            item { ThinkingBubble() }
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(600) },
                    modifier = Modifier.weight(1f),
                    enabled = state.available,
                    placeholder = {
                        Text(
                            tr("Escribe o dicta…", "Type or speak…", "Écris ou dicte…", "Schreiben oder sprechen…", "Scrivi o detta…", "入力または音声で…"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    shape = RoundedCornerShape(28.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                )
                RoundIcon(Icons.Rounded.Mic, tr("Hablar", "Speak", "Parler", "Sprechen", "Parla", "話す"), BlueSoft, tint = Blue, size = 56, enabled = state.available && !state.busy, onClick = onMic)
                RoundIcon(Icons.Rounded.ArrowUpward, tr("Enviar", "Send", "Envoyer", "Senden", "Invia", "送信"), Orange, tint = Color.White, size = 56, enabled = state.available && !state.busy && input.isNotBlank()) { submit() }
            }
        }
    }

    if (keyDialog) KeyDialog(current = testKey, onSave = { viewModel.setTestKey(it); keyDialog = false }, onDismiss = { keyDialog = false })
}

private fun remainingText(remaining: Int?): String? = remaining?.let {
    tr(
        "Te quedan $it preguntas hoy",
        "You have $it questions left today",
        "Il te reste $it questions aujourd’hui",
        "Heute noch $it Fragen übrig",
        "Oggi ti restano $it domande",
        "今日はあと $it 回質問できます",
    )
}

@Composable
private fun RoundIcon(
    icon: ImageVector,
    description: String,
    background: Color,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Int = 44,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (enabled) background else background.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else tint.copy(alpha = 0.5f))
    }
}

@Composable
private fun EmptyState(available: Boolean, canPasteKey: Boolean, onExample: (String) -> Unit, onPasteKey: () -> Unit) {
    val examples = listOf(
        tr("Avísame mañana si el Bitcoin supera los 80.000 dólares", "Tell me tomorrow if Bitcoin goes above 80,000 dollars", "Préviens-moi demain si le Bitcoin dépasse 80 000 dollars", "Sag mir morgen Bescheid, wenn Bitcoin über 80.000 Dollar steigt", "Avvisami domani se il Bitcoin supera gli 80.000 dollari", "明日ビットコインが8万ドルを超えたら知らせて"),
        tr("Avísame mañana a las 9 con los resultados del escrutinio de las elecciones", "Tomorrow at 9, tell me the election results", "Demain à 9 h, donne-moi les résultats des élections", "Sag mir morgen um 9 die Wahlergebnisse", "Domani alle 9 dimmi i risultati delle elezioni", "明日9時に選挙の開票結果を教えて"),
        tr("Si mañana va a llover, recuérdame a las 8:15 que coja el paraguas", "If it’s going to rain tomorrow, remind me at 8:15 to take an umbrella", "S’il pleut demain, rappelle-moi à 8 h 15 de prendre un parapluie", "Wenn es morgen regnet, erinnere mich um 8:15 an den Schirm", "Se domani piove, ricordami alle 8:15 di prendere l’ombrello", "明日雨なら8時15分に傘を持つよう知らせて"),
        tr("Si se suspende el partido del Madrid de mañana, crea una cena a las 21:00 y compártela con el grupo Futboleros", "If tomorrow’s Real Madrid match is called off, add a dinner at 9 pm and share it with the Football group", "Si le match du Real demain est annulé, crée un dîner à 21 h et partage-le avec le groupe Foot", "Wenn das Real-Spiel morgen ausfällt, trag ein Abendessen um 21 Uhr ein und teile es mit der Fußballgruppe", "Se la partita del Real di domani salta, crea una cena alle 21 e condividila con il gruppo Calcio", "明日のレアルの試合が中止なら21時に夕食を入れてサッカー仲間と共有して"),
        tr("Abre La 1 mañana a las 07:00", "Open BBC One tomorrow at 7:00", "Ouvre TF1 demain à 7 h", "Öffne morgen um 7 Uhr Das Erste", "Apri Rai 1 domani alle 7", "明日7時にNHK総合を開いて"),
        tr("¿Qué puedo cenar con huevos, patatas y espinacas?", "What can I cook with eggs, potatoes and spinach?", "Que cuisiner avec des œufs, des pommes de terre et des épinards ?", "Was koche ich mit Eiern, Kartoffeln und Spinat?", "Cosa cucino con uova, patate e spinaci?", "卵とじゃがいもとほうれん草で何が作れる？"),
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!available) {
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (canPasteKey) {
                            tr(
                                "Para probar el asistente, pega una clave de la API de Claude (consola de Claude, con saldo). Se guarda solo en este móvil.",
                                "To try the assistant, paste a Claude API key (Claude Console, with credit). It’s stored only on this phone.",
                                "Pour essayer l’assistant, colle une clé d’API Claude (console Claude, avec crédit). Elle reste sur ce téléphone.",
                                "Zum Testen füge einen Claude-API-Schlüssel ein (Claude Console, mit Guthaben). Er bleibt nur auf diesem Handy.",
                                "Per provare l’assistente, incolla una chiave API di Claude (console Claude, con credito). Resta solo su questo telefono.",
                                "試すには Claude の API キー（Claude Console・残高あり）を貼り付けてください。このスマホにだけ保存されます。",
                            )
                        } else {
                            tr(
                                "El asistente aún no está disponible en esta versión.",
                                "The assistant isn’t available in this version yet.",
                                "L’assistant n’est pas encore disponible dans cette version.",
                                "Der Assistent ist in dieser Version noch nicht verfügbar.",
                                "L’assistente non è ancora disponibile in questa versione.",
                                "このバージョンではアシスタントはまだ使えません。",
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (canPasteKey) {
                        BigButton(
                            tr("Pegar clave de la API", "Paste API key", "Coller la clé d’API", "API-Schlüssel einfügen", "Incolla chiave API", "API キーを貼り付け"),
                            onClick = onPasteKey,
                            style = ButtonStyle.Orange,
                            icon = Icons.Rounded.Settings,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.wakeagenda.app.ui.components.AiBadge(size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                tr("Prueba a decirme…", "Try saying…", "Essaie de me dire…", "Probiere zum Beispiel…", "Prova a dirmi…", "こう言ってみてください…"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        for (example in examples) {
            SoftCard(onClick = if (available) ({ onExample(example) }) else null, contentPadding = 14.dp) {
                Text(example, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            color = Orange,
            shape = RoundedCornerShape(24.dp, 24.dp, 6.dp, 24.dp),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = Color.White, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun NoticeBubble(text: String) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text, Modifier.padding(16.dp), color = ErrorRed, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ThinkingBubble() {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.wakeagenda.app.ui.components.AiBadge(size = 26.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                tr("Pensando… (si hay que buscar en la web, tarda un poco)", "Thinking… (searching the web takes a moment)", "Je réfléchis… (une recherche web prend un instant)", "Ich denke nach… (die Websuche dauert einen Moment)", "Sto pensando… (la ricerca sul web richiede un attimo)", "考え中…（ウェブ検索には少し時間がかかります）"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BotBlock(item: ChatItem.Bot, viewModel: AssistantViewModel, onOpenUrl: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (item.text.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp, 24.dp, 24.dp, 6.dp), modifier = Modifier.widthIn(max = 340.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.text, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        com.wakeagenda.app.daily.AiReportButton("assistant", item.text)
                    }
                    for (source in item.sources) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpenUrl(source.url) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = Blue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(source.title, color = Blue, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        for (card in item.cards) {
            ActionCardView(card, onSave = { viewModel.save(card.id) }, onDiscard = { viewModel.discard(card.id) }, onUndo = { viewModel.undo(card.id) })
        }
    }
}

@Composable
private fun ActionCardView(card: ActionCard, onSave: () -> Unit, onDiscard: () -> Unit, onUndo: () -> Unit) {
    val text = AssistantText.describe(card.action)
    val (icon, tint, soft) = when (card.action) {
        is AssistantAction.CreateAlarm -> Triple(Icons.Rounded.Alarm, Orange, OrangeSoft)
        is AssistantAction.CreateEvent -> Triple(Icons.Rounded.Event, Blue, BlueSoft)
        is AssistantAction.CreateReminder -> Triple(Icons.Rounded.Notifications, Violet, VioletSoft)
        is AssistantAction.WatchDate -> Triple(Icons.Rounded.Visibility, Amber, AmberSoft)
        is AssistantAction.SmartAlert -> Triple(Icons.Rounded.NotificationsActive, com.wakeagenda.app.ui.components.AiPurple, com.wakeagenda.app.ui.components.AiPurple.copy(alpha = 0.14f))
        is AssistantAction.OpenInApp -> Triple(Icons.Rounded.PlayArrow, Blue, BlueSoft)
    }
    val dimmed = card.status == CardStatus.DISCARDED
    SoftCard(contentPadding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, tint = tint, background = soft, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (text.subtitle.isNotBlank()) {
                        Text(text.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            when (card.status) {
                CardStatus.PENDING, CardStatus.FAILED -> {
                    if (card.status == CardStatus.FAILED && card.message.isNotBlank()) {
                        Text(card.message, color = ErrorRed, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        BigButton(
                            tr("Guardar", "Save", "Enregistrer", "Speichern", "Salva", "保存"),
                            onClick = onSave,
                            style = ButtonStyle.Green,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                        BigButton(
                            tr("Descartar", "Dismiss", "Ignorer", "Verwerfen", "Scarta", "破棄"),
                            onClick = onDiscard,
                            style = ButtonStyle.Soft,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                CardStatus.WORKING -> Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                CardStatus.SAVED -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✓ " + card.message, color = Green, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (card.canUndo) {
                        TextButton(onClick = onUndo) {
                            Text(tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "元に戻す"), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                CardStatus.DISCARDED -> Text(
                    card.message.ifBlank { tr("Descartado", "Dismissed", "Ignoré", "Verworfen", "Scartato", "破棄しました") },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun KeyDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Clave de la API de Claude", "Claude API key", "Clé d’API Claude", "Claude-API-Schlüssel", "Chiave API di Claude", "Claude の API キー")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr(
                        "Solo para probar. Se guarda en este móvil y desaparece al borrar los datos de la app. La versión publicada usa un servidor propio, sin claves en el móvil.",
                        "For testing only. It’s stored on this phone and disappears when you clear the app’s data. The published version uses a server, with no keys on the phone.",
                        "Pour tester uniquement. Elle reste sur ce téléphone et disparaît si tu effaces les données de l’appli. La version publiée utilise un serveur, sans clé sur le téléphone.",
                        "Nur zum Testen. Sie wird auf diesem Handy gespeichert und verschwindet, wenn du die App-Daten löschst. Die veröffentlichte Version nutzt einen Server, ohne Schlüssel auf dem Handy.",
                        "Solo per provare. Resta su questo telefono e sparisce se cancelli i dati dell’app. La versione pubblicata usa un server, senza chiavi sul telefono.",
                        "テスト専用です。このスマホに保存され、アプリのデータを消すと消えます。公開版はサーバーを使い、スマホにキーは置きません。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(300) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text("sk-ant-…") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text(tr("Guardar", "Save", "Enregistrer", "Speichern", "Salva", "保存"), style = MaterialTheme.typography.titleMedium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), style = MaterialTheme.typography.titleMedium)
            }
        },
    )
}
