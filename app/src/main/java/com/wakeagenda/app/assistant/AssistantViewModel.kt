package com.wakeagenda.app.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.i18n.tr
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CardStatus { PENDING, WORKING, SAVED, DISCARDED, FAILED }

data class ActionCard(
    val id: Int,
    val action: AssistantAction,
    val status: CardStatus = CardStatus.PENDING,
    val message: String = "",
    val canUndo: Boolean = false,
)

sealed interface ChatItem {
    /** Cuándo llegó el mensaje (la hora del bocadillo). */
    val at: Long
    data class User(val text: String, override val at: Long = System.currentTimeMillis()) : ChatItem
    data class Bot(val text: String, val sources: List<Source>, val cards: List<ActionCard>, override val at: Long = System.currentTimeMillis()) : ChatItem
    data class Notice(val text: String, override val at: Long = System.currentTimeMillis()) : ChatItem
}

data class AssistantUiState(
    val items: List<ChatItem> = emptyList(),
    val busy: Boolean = false,
    /** Hay servidor o clave de prueba. */
    val available: Boolean = false,
    /** Se puede pegar una clave de prueba (versión de depuración sin servidor). */
    val canPasteKey: Boolean = false,
    /** Preguntas que quedan hoy; null = sin límite. */
    val remaining: Int? = null,
)

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val repository: AssistantRepository,
    private val executor: AssistantExecutor,
    private val config: AssistantConfig,
) : ViewModel() {

    private val _state = MutableStateFlow(snapshot(emptyList(), busy = false))
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    val testKey = config.testKey
    fun setTestKey(value: String) {
        config.setTestKey(value)
        _state.update { snapshot(it.items, it.busy) }
    }

    private val undos = HashMap<Int, suspend () -> Unit>()
    private var nextCardId = 1

    private fun snapshot(items: List<ChatItem>, busy: Boolean) = AssistantUiState(
        items = items,
        busy = busy,
        available = config.isAvailable,
        canPasteKey = config.canPasteKey,
        remaining = config.remainingToday(),
    )

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || _state.value.busy) return
        val history = historyOf(_state.value.items)
        _state.update { snapshot(it.items + ChatItem.User(text), busy = true) }
        viewModelScope.launch {
            val item = when (val outcome = repository.ask(text, history)) {
                is AssistantOutcome.Success -> botItem(outcome.value)
                is AssistantOutcome.Failure -> ChatItem.Notice(failureText(outcome))
            }
            _state.update { snapshot(it.items + item, busy = false) }
            // Abrir algo ya («pon La 1») no necesita confirmación: se hace al momento.
            if (item is ChatItem.Bot) {
                item.cards.filter { val a = it.action; a is AssistantAction.OpenInApp && a.at == null }.forEach { save(it.id) }
            }
        }
    }

    /** Lo hablado hasta ahora (texto del usuario y del asistente; los avisos de error no cuentan). */
    private fun historyOf(items: List<ChatItem>): List<Turn> = items.mapNotNull { item ->
        when (item) {
            is ChatItem.User -> Turn(fromUser = true, text = item.text)
            is ChatItem.Bot -> {
                val actions = item.cards.joinToString("; ") { AssistantText.describe(it.action).let { t -> "${t.title} (${t.subtitle})" } }
                val text = listOf(item.text, if (actions.isEmpty()) "" else "[Propuesto: $actions]").filter { it.isNotBlank() }.joinToString(" ")
                if (text.isBlank()) null else Turn(fromUser = false, text = text)
            }
            is ChatItem.Notice -> null
        }
    }.takeLast(8)

    private fun botItem(reply: AssistantReply): ChatItem {
        if (reply.text.isEmpty() && reply.actions.isEmpty()) {
            return ChatItem.Notice(
                tr(
                    "No he sabido qué hacer con eso. ¿Me lo dices de otra forma?",
                    "I didn’t know what to do with that. Could you put it another way?",
                    "Je n’ai pas su quoi en faire. Peux-tu le formuler autrement ?",
                    "Damit konnte ich nichts anfangen. Kannst du es anders sagen?",
                    "Non ho capito cosa fare. Puoi dirlo in un altro modo?",
                    "うまく理解できませんでした。別の言い方でお願いします。",
                ),
            )
        }
        val cards = reply.actions.map { ActionCard(nextCardId++, it) }
        return ChatItem.Bot(reply.text, reply.sources, cards)
    }

    fun save(cardId: Int) {
        val card = findCard(cardId) ?: return
        if (card.status != CardStatus.PENDING && card.status != CardStatus.FAILED) return
        updateCard(cardId) { it.copy(status = CardStatus.WORKING) }
        viewModelScope.launch {
            val result = try {
                executor.execute(card.action)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ExecResult(false, tr("No se ha podido guardar.", "Couldn’t save it.", "Impossible d’enregistrer.", "Konnte nicht gespeichert werden.", "Impossibile salvare.", "保存できませんでした。"))
            }
            val undo = result.undo
            if (undo != null) undos[cardId] = undo
            updateCard(cardId) {
                it.copy(
                    status = if (result.ok) CardStatus.SAVED else CardStatus.FAILED,
                    message = result.summary,
                    canUndo = result.ok && undo != null,
                )
            }
            _state.update { snapshot(it.items, it.busy) }
        }
    }

    fun discard(cardId: Int) {
        updateCard(cardId) { if (it.status == CardStatus.PENDING || it.status == CardStatus.FAILED) it.copy(status = CardStatus.DISCARDED) else it }
    }

    fun undo(cardId: Int) {
        val reverse = undos.remove(cardId) ?: return
        updateCard(cardId) { it.copy(status = CardStatus.WORKING, canUndo = false) }
        viewModelScope.launch {
            try {
                reverse()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Si no se pudo deshacer, se queda como estaba.
            }
            updateCard(cardId) {
                it.copy(
                    status = CardStatus.DISCARDED,
                    message = tr("Deshecho", "Undone", "Annulé", "Rückgängig gemacht", "Annullato", "元に戻しました"),
                )
            }
        }
    }

    private fun findCard(id: Int): ActionCard? =
        _state.value.items.filterIsInstance<ChatItem.Bot>().flatMap { it.cards }.firstOrNull { it.id == id }

    private fun updateCard(id: Int, change: (ActionCard) -> ActionCard) {
        _state.update { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item is ChatItem.Bot && item.cards.any { it.id == id }) {
                        item.copy(cards = item.cards.map { if (it.id == id) change(it) else it })
                    } else {
                        item
                    }
                },
            )
        }
    }

    private val quotaLimit: Int
        get() = if (config.isPremium) AssistantConfig.PREMIUM_DAILY_REQUESTS else AssistantConfig.FREE_DAILY_REQUESTS

    private fun failureText(f: AssistantOutcome.Failure): String {
        val base = when (f.kind) {
            FailureKind.NOT_CONFIGURED -> tr(
                "El asistente aún no está configurado.",
                "The assistant isn’t set up yet.",
                "L’assistant n’est pas encore configuré.",
                "Der Assistent ist noch nicht eingerichtet.",
                "L’assistente non è ancora configurato.",
                "アシスタントはまだ設定されていません。",
            )
            FailureKind.OFFLINE -> tr(
                "Sin conexión. Inténtalo de nuevo cuando tengas internet.",
                "No connection. Try again when you’re online.",
                "Pas de connexion. Réessaie quand tu auras internet.",
                "Keine Verbindung. Versuche es erneut, wenn du online bist.",
                "Nessuna connessione. Riprova quando sei online.",
                "接続できません。オンラインになってからもう一度お試しください。",
            )
            FailureKind.RATE_LIMITED ->
                if (f.detail == AssistantRepository.QUOTA) {
                    tr(
                        "Has usado las ${quotaLimit} preguntas de hoy. Mañana tendrás más; con Premium tienes muchas más y un asistente más capaz.",
                        "You’ve used today’s ${quotaLimit} questions. You’ll get more tomorrow; Premium gives you many more and a smarter assistant.",
                        "Tu as utilisé les ${quotaLimit} questions du jour. Demain, tu en auras d’autres ; avec Premium, bien plus et un assistant plus capable.",
                        "Du hast die ${quotaLimit} Fragen für heute verbraucht. Morgen gibt es neue; mit Premium viel mehr und einen klügeren Assistenten.",
                        "Hai usato le ${quotaLimit} domande di oggi. Domani ne avrai altre; con Premium molte di più e un assistente più capace.",
                        "今日の ${quotaLimit} 回の質問を使い切りました。明日また使えます。Premium ならもっと多く、より賢いアシスタントを使えます。",
                    )
                } else {
                    tr(
                        "Demasiadas preguntas seguidas. Espera un minuto.",
                        "Too many questions in a row. Wait a minute.",
                        "Trop de questions d’affilée. Attends une minute.",
                        "Zu viele Fragen hintereinander. Warte eine Minute.",
                        "Troppe domande di seguito. Aspetta un minuto.",
                        "質問が続きすぎています。1 分ほど待ってください。",
                    )
                }
            FailureKind.UNAUTHORIZED -> tr(
                "La clave de la API no es válida.",
                "The API key isn’t valid.",
                "La clé d’API n’est pas valide.",
                "Der API-Schlüssel ist ungültig.",
                "La chiave API non è valida.",
                "API キーが無効です。",
            )
            FailureKind.SERVER -> tr(
                "El asistente no responde ahora mismo. Inténtalo dentro de un rato.",
                "The assistant isn’t responding right now. Try again in a while.",
                "L’assistant ne répond pas pour le moment. Réessaie dans un instant.",
                "Der Assistent antwortet gerade nicht. Versuche es später noch einmal.",
                "L’assistente non risponde in questo momento. Riprova tra poco.",
                "アシスタントが応答していません。しばらくしてからお試しください。",
            )
            FailureKind.BAD_RESPONSE -> tr(
                "No he entendido la respuesta. Inténtalo otra vez.",
                "I couldn’t understand the reply. Try again.",
                "Je n’ai pas compris la réponse. Réessaie.",
                "Ich konnte die Antwort nicht verstehen. Versuche es noch einmal.",
                "Non ho capito la risposta. Riprova.",
                "返答を理解できませんでした。もう一度お試しください。",
            )
        }
        // En las versiones de prueba se enseña el motivo técnico para poder diagnosticar.
        return if (BuildConfig.DEBUG && f.detail.isNotBlank() && f.detail != AssistantRepository.QUOTA) "$base (${f.detail.take(160)})" else base
    }
}
