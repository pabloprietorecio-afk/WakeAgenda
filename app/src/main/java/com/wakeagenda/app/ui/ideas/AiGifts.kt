package com.wakeagenda.app.ui.ideas

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.Orange
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

data class GiftIdea(val title: String, val why: String, val price: String, val search: String)

sealed interface GiftState {
    data object Idle : GiftState
    data object Loading : GiftState
    data class Ideas(val ideas: List<GiftIdea>) : GiftState
    data class Error(val message: String) : GiftState
}

enum class GiftOccasion(val key: String) { BIRTHDAY("birthday"), ANNIVERSARY("anniversary"), CHRISTMAS("christmas"), OTHER("other") }

object GiftParser {
    fun parse(text: String): List<GiftIdea> = runCatching {
        val array = JSONObject(text).getJSONArray("ideas")
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title").trim()
            val search = o.optString("search").trim()
            if (title.isEmpty() || search.isEmpty()) null else GiftIdea(title, o.optString("why").trim(), o.optString("price").trim(), search)
        }
    }.getOrDefault(emptyList())
}

/** Resultado de la llamada al servidor: así el mensaje de error dice qué ha pasado de verdad. */
sealed interface GiftReply {
    data class Ok(val body: String) : GiftReply
    data class Server(val code: Int, val detail: String) : GiftReply
    data object Network : GiftReply
}

object GiftErrors {
    fun message(reply: GiftReply?): String = when (reply) {
        GiftReply.Network, null -> tr(
            "No he podido conectar con el servidor de ideas. Revisa la conexión y vuelve a probar.",
            "I couldn’t reach the ideas server. Check your connection and try again.",
            "Je n’ai pas pu joindre le serveur d’idées. Vérifie ta connexion et réessaie.",
            "Der Ideen-Server ist nicht erreichbar. Prüfe deine Verbindung und versuche es erneut.",
            "Non riesco a raggiungere il server delle idee. Controlla la connessione e riprova.",
            "アイデアのサーバーに接続できませんでした。接続を確認してもう一度お試しください。",
        )
        is GiftReply.Server -> if (reply.code == 429) tr(
            "Demasiadas peticiones seguidas. Espera un minuto y vuelve a probar.",
            "Too many requests in a row. Wait a minute and try again.",
            "Trop de demandes d’affilée. Attends une minute et réessaie.",
            "Zu viele Anfragen hintereinander. Warte eine Minute und versuche es erneut.",
            "Troppe richieste di fila. Aspetta un minuto e riprova.",
            "リクエストが続きすぎました。1分待ってからもう一度お試しください。",
        ) else tr(
            "El servidor de ideas ha fallado. Vuelve a probar en un rato.",
            "The ideas server failed. Try again in a while.",
            "Le serveur d’idées a échoué. Réessaie dans un moment.",
            "Der Ideen-Server hatte einen Fehler. Versuche es später erneut.",
            "Il server delle idee ha avuto un errore. Riprova tra poco.",
            "アイデアのサーバーでエラーが起きました。しばらくしてからもう一度お試しください。",
        ) + code(reply)
        is GiftReply.Ok -> tr(
            "Esta vez no han salido ideas. Prueba a contarlo de otra forma.",
            "No ideas came out this time. Try describing it another way.",
            "Aucune idée cette fois. Essaie de le décrire autrement.",
            "Diesmal kamen keine Ideen. Beschreib es einmal anders.",
            "Questa volta non sono uscite idee. Prova a descriverlo in un altro modo.",
            "今回はアイデアが出ませんでした。別の言い方で試してください。",
        )
    }

    /** Código corto para poder buscar el fallo en el log del servidor, p. ej. «(502 · api 400)». */
    private fun code(r: GiftReply.Server): String {
        val parts = listOfNotNull(r.code.takeIf { it > 0 }?.toString(), r.detail.ifBlank { null })
        return if (parts.isEmpty()) "" else parts.joinToString(" · ", prefix = " (", postfix = ")")
    }
}

/**
 * Ideas de regalo con IA (Premium). Solo sale del móvil lo que el usuario escribe sobre la persona (sin nombre), la
 * ocasión, el presupuesto, el idioma y el país. El servidor (worker/src/gifts.js) guarda la clave de la API.
 */
@HiltViewModel
class AiGiftsViewModel @Inject constructor(private val userPrefs: UserPrefs) : ViewModel() {
    private val _state = MutableStateFlow<GiftState>(GiftState.Idle)
    val state: StateFlow<GiftState> = _state

    val available: Boolean get() = BuildConfig.AI_ENDPOINT.isNotBlank()

    fun reset() { _state.value = GiftState.Idle }

    fun ask(about: String, occasion: GiftOccasion, budget: String) {
        if (about.isBlank() || _state.value == GiftState.Loading) return
        _state.value = GiftState.Loading
        viewModelScope.launch {
            val body = JSONObject()
                .put("about", about.trim().take(400))
                .put("occasion", occasion.key)
                .put("budget", budget.trim().take(40))
                .put("language", LanguageManager.currentOrDefault().tag)
                .put("country", userPrefs.homePlace.value?.countryCode.orEmpty().uppercase())
                .put("premium", true)
            val reply = withContext(Dispatchers.IO) { post("${BuildConfig.AI_ENDPOINT.trim().trimEnd('/')}/regalos", body.toString()) }
            val ideas = (reply as? GiftReply.Ok)?.let { GiftParser.parse(it.body) }.orEmpty()
            _state.value = if (ideas.isNotEmpty()) GiftState.Ideas(ideas) else GiftState.Error(GiftErrors.message(reply))
        }
    }

    private fun post(url: String, json: String): GiftReply {
        val c = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 60_000
                setRequestProperty("content-type", "application/json")
            }
        } catch (_: Exception) {
            return GiftReply.Network
        }
        return try {
            c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code in 200..299) {
                GiftReply.Ok(c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            } else {
                val detail = runCatching {
                    c.errorStream?.bufferedReader(Charsets.UTF_8)?.use { JSONObject(it.readText()).optString("error") }
                }.getOrNull().orEmpty()
                GiftReply.Server(code, detail.take(40))
            }
        } catch (_: java.io.IOException) {
            GiftReply.Network
        } catch (_: Exception) {
            GiftReply.Server(0, "")
        } finally {
            c.disconnect()
        }
    }
}

/** Tarjeta de la pestaña Ideas. Sin Premium lleva a la pantalla de Premium. */
@Composable
fun AiGiftCard(isPremium: Boolean, onGoPremium: () -> Unit, viewModel: AiGiftsViewModel = hiltViewModel()) {
    if (!viewModel.available) return
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Orange.copy(alpha = 0.12f))
            .clickable { if (isPremium) open = true else onGoPremium() }
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.wakeagenda.app.ui.components.AiBadge(size = 52.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tr("Ideas de regalo a medida", "Tailor-made gift ideas", "Idées cadeaux sur mesure", "Geschenkideen nach Maß", "Idee regalo su misura", "ぴったりのギフトアイデア"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                tr(
                    "Cuéntame cómo es la persona y te propongo regalos pensados para ella.",
                    "Tell me what the person is like and I’ll suggest gifts made for them.",
                    "Dis-moi comment est la personne et je te propose des cadeaux pensés pour elle.",
                    "Erzähl mir, wie die Person ist, und ich schlage passende Geschenke vor.",
                    "Raccontami com’è la persona e ti propongo regali pensati per lei.",
                    "相手のことを教えてくれれば、その人に合うギフトを提案します。",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!isPremium) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.WorkspacePremium, contentDescription = "Premium", tint = Orange, modifier = Modifier.size(26.dp))
        }
    }
    if (open) AiGiftDialog(viewModel) { open = false; viewModel.reset() }
}

@Composable
private fun AiGiftDialog(viewModel: AiGiftsViewModel, onDismiss: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var about by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var occasion by remember { mutableStateOf(GiftOccasion.BIRTHDAY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = Orange) },
        title = { Text(tr("Ideas de regalo", "Gift ideas", "Idées cadeaux", "Geschenkideen", "Idee regalo", "ギフトのアイデア")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (val s = state) {
                    is GiftState.Ideas -> s.ideas.forEach { idea ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable {
                                    val url = "https://www.google.com/search?tbm=shop&q=" + Uri.encode(idea.search)
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                .padding(14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(idea.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.Search, contentDescription = tr("Buscar", "Search", "Chercher", "Suchen", "Cerca", "検索"), tint = Orange)
                            }
                            if (idea.why.isNotBlank()) Text(idea.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(idea.price, style = MaterialTheme.typography.labelLarge, color = Orange, modifier = Modifier.weight(1f))
                                com.wakeagenda.app.daily.AiReportButton("gift", "${idea.title} — ${idea.why}")
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = about,
                            onValueChange = { about = it.take(400) },
                            label = { Text(tr("¿Cómo es? Gustos, aficiones, edad…", "What are they like? Tastes, hobbies, age…", "Comment est-elle ? Goûts, loisirs, âge…", "Wie ist die Person? Vorlieben, Hobbys, Alter …", "Com’è? Gusti, passioni, età…", "どんな人？好み・趣味・年齢など")) },
                            minLines = 3,
                            // Dictar por voz: lo dicho se añade a lo escrito, así se puede dictar en varias veces.
                            trailingIcon = {
                                com.wakeagenda.app.ui.components.DictationButton(
                                    onResult = { spoken -> about = com.wakeagenda.app.ui.components.appendDictated(about, spoken).take(400) },
                                    size = 40.dp,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GiftOccasion.entries.forEach { o ->
                                val selected = o == occasion
                                Text(
                                    occasionLabel(o),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) Orange else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { occasion = o }
                                        .heightIn(min = 40.dp)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = budget,
                            onValueChange = { budget = it.take(40) },
                            label = { Text(tr("Presupuesto (opcional)", "Budget (optional)", "Budget (facultatif)", "Budget (optional)", "Budget (facoltativo)", "予算（任意）")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            tr(
                                "No pongas nombres: basta con describir a la persona. Las ideas las genera una IA y pueden no encajar del todo.",
                                "No names needed: just describe the person. Ideas are AI-generated and may not fit perfectly.",
                                "Pas besoin de nom : décris simplement la personne. Les idées sont générées par une IA et peuvent ne pas convenir parfaitement.",
                                "Keine Namen nötig: Beschreib einfach die Person. Die Ideen erstellt eine KI und passen vielleicht nicht perfekt.",
                                "Niente nomi: basta descrivere la persona. Le idee sono generate da un’IA e potrebbero non essere perfette.",
                                "名前は不要です。相手の特徴だけ書いてください。アイデアは AI が作るため、合わない場合もあります。",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (s is GiftState.Error) Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        if (s is GiftState.Loading) Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = Orange, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(tr("Pensando ideas…", "Thinking of ideas…", "Je réfléchis…", "Ich denke nach …", "Sto pensando…", "考え中…"))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (state is GiftState.Ideas) {
                TextButton(onClick = { viewModel.reset() }) { Text(tr("Otra persona", "Someone else", "Autre personne", "Andere Person", "Altra persona", "別の人"), style = MaterialTheme.typography.titleMedium) }
            } else {
                Button(onClick = { viewModel.ask(about, occasion, budget) }, enabled = about.isNotBlank() && state != GiftState.Loading) {
                    Text(tr("Proponer ideas", "Suggest ideas", "Proposer", "Vorschlagen", "Proponi idee", "提案する"), style = MaterialTheme.typography.titleMedium)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), style = MaterialTheme.typography.titleMedium) }
        },
    )
}

private fun occasionLabel(o: GiftOccasion): String = when (o) {
    GiftOccasion.BIRTHDAY -> tr("Cumpleaños", "Birthday", "Anniversaire", "Geburtstag", "Compleanno", "誕生日")
    GiftOccasion.ANNIVERSARY -> tr("Aniversario", "Anniversary", "Anniversaire de couple", "Jahrestag", "Anniversario", "記念日")
    GiftOccasion.CHRISTMAS -> tr("Navidad", "Christmas", "Noël", "Weihnachten", "Natale", "クリスマス")
    GiftOccasion.OTHER -> tr("Otro", "Other", "Autre", "Anderes", "Altro", "その他")
}
