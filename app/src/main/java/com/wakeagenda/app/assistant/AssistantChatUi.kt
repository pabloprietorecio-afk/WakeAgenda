package com.wakeagenda.app.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.agenda.style
import com.wakeagenda.app.ui.components.AiBadge
import com.wakeagenda.app.ui.components.AiPurple
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.ui.theme.LocalDarkTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * El asistente como un chat de mensajería: cabecera del «contacto» WakeAgenda IA, fondo de conversación, bocadillos con
 * colita y hora (✓✓ en los propios), «escribiendo…» y un «bup» suave con cada mensaje.
 */

internal object ChatColors {
    @Composable fun wallpaper() = if (LocalDarkTheme.current) Color(0xFF14121F) else Color(0xFFF1EEF8)
    @Composable fun user() = if (LocalDarkTheme.current) Color(0xFF3D3480) else Color(0xFFDCD6FA)
    @Composable fun bot() = if (LocalDarkTheme.current) Color(0xFF232036) else Color.White
    @Composable fun ink() = if (LocalDarkTheme.current) Color(0xFFEDEBFA) else Color(0xFF1B1840)
    @Composable fun time() = if (LocalDarkTheme.current) Color(0xFFA9A4C8) else Color(0xFF7A7699)
    val ticks = Color(0xFF53A6F5)
}

private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun timeOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(clock)

/** Bocadillo con colita arriba: a la izquierda los del asistente, a la derecha los del usuario. */
private class BubbleShape(private val fromUser: Boolean, private val tail: Dp, private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { tail.toPx() }
        val r = with(density) { radius.toPx() }
        val path = Path()
        if (fromUser) {
            path.addRoundRect(
                RoundRect(0f, 0f, size.width - t, size.height, CornerRadius(r), CornerRadius(0f), CornerRadius(r), CornerRadius(r)),
            )
            path.moveTo(size.width - t - 1f, 0f)
            path.lineTo(size.width, 0f)
            path.lineTo(size.width - t - 1f, t * 1.5f)
            path.close()
        } else {
            path.addRoundRect(
                RoundRect(t, 0f, size.width, size.height, CornerRadius(0f), CornerRadius(r), CornerRadius(r), CornerRadius(r)),
            )
            path.moveTo(t + 1f, 0f)
            path.lineTo(0f, 0f)
            path.lineTo(t + 1f, t * 1.5f)
            path.close()
        }
        return Outline.Generic(path)
    }
}

private val TAIL = 8.dp

/** Un mensaje: el contenido y, abajo a la derecha, la hora (y ✓✓ si es del usuario). */
@Composable
internal fun ChatBubble(
    fromUser: Boolean,
    time: Long,
    modifier: Modifier = Modifier,
    color: Color = if (fromUser) ChatColors.user() else ChatColors.bot(),
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Box(
            modifier
                .widthIn(max = 330.dp)
                .shadow(1.dp, BubbleShape(fromUser, TAIL, 14.dp))
                .background(color, BubbleShape(fromUser, TAIL, 14.dp))
                .padding(start = if (fromUser) 12.dp else 12.dp + TAIL, end = if (fromUser) 12.dp + TAIL else 12.dp, top = 8.dp, bottom = 6.dp),
        ) {
            Column {
                content()
                Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(timeOf(time), fontSize = 11.sp, color = ChatColors.time())
                    if (fromUser) {
                        Spacer(Modifier.width(3.dp))
                        Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = ChatColors.ticks, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

/** «Escribiendo…»: tres puntos que botan dentro de un bocadillo del asistente. */
@Composable
internal fun TypingBubble() {
    val transition = rememberInfiniteTransition(label = "typing")
    val phase by transition.animateFloat(0f, 3f, infiniteRepeatable(tween(900)), label = "dots")
    ChatBubble(fromUser = false, time = System.currentTimeMillis()) {
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until 3) {
                val lift = ((phase - i).let { if (it in 0f..1f) kotlin.math.sin(it * Math.PI).toFloat() else 0f }) * 5f
                Box(Modifier.offset(y = (-lift).dp).size(8.dp).clip(CircleShape).background(AiPurple.copy(alpha = 0.55f + 0.45f * (lift / 5f))))
            }
        }
    }
}

/** Aviso centrado, como los de los chats («Hoy», o que las peticiones las procesa una IA). */
@Composable
internal fun ChatNote(text: String, icon: ImageVector? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Surface(
            color = if (LocalDarkTheme.current) Color(0xFF2E2A1C) else Color(0xFFFFF5C9),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = ChatColors.time(), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(text, fontSize = 12.5.sp, color = ChatColors.time(), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun DayChip(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Surface(color = ChatColors.bot(), shape = RoundedCornerShape(10.dp), shadowElevation = 1.dp) {
            Text(text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), fontSize = 12.5.sp, color = ChatColors.time(), fontWeight = FontWeight.Medium)
        }
    }
}

/** El «bup» de burbuja: uno al enviar y otro al recibir. Solo suena con el móvil en modo sonido (no en silencio ni vibración). */
internal class ChatSounds(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val sent = pool.load(context, R.raw.ai_bubble_out, 1)
    private val received = pool.load(context, R.raw.ai_bubble_in, 1)

    fun play(fromUser: Boolean) {
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        pool.play(if (fromUser) sent else received, 0.7f, 0.7f, 1, 0, 1f)
    }

    fun release() = pool.release()
}

@Composable
internal fun rememberChatSounds(): ChatSounds {
    val context = LocalContext.current
    val sounds = remember { ChatSounds(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { sounds.release() } }
    return sounds
}

/**
 * Cabecera del chat: el «contacto» WakeAgenda IA con su estado («en línea» o «escribiendo…») y, debajo, los enlaces a las
 * peticiones pendientes y a Premium.
 */
@Composable
internal fun ChatHeader(
    busy: Boolean,
    remaining: Int?,
    monthly: Boolean,
    pendingCount: Int,
    canPasteKey: Boolean,
    onBack: () -> Unit,
    onKey: () -> Unit,
    onPending: () -> Unit,
    onPremium: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(AiPurple, Color(0xFF4A3AB0))))) {
        Column(Modifier.statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), tint = Color.White)
                }
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    AiBadge(size = 38.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("WakeAgenda IA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1)
                    val status = when {
                        busy -> tr("escribiendo…", "typing…", "écrit…", "schreibt…", "sta scrivendo…", "入力中…")
                        remaining != null -> tr("en línea", "online", "en ligne", "online", "online", "オンライン") + " · " + remainingShort(remaining, monthly)
                        else -> tr("en línea", "online", "en ligne", "online", "online", "オンライン")
                    }
                    Text(status, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (canPasteKey) {
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onKey), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Settings, contentDescription = tr("Clave de la API", "API key", "Clé d’API", "API-Schlüssel", "Chiave API", "API キー"), tint = Color.White)
                    }
                }
            }
            Row(Modifier.padding(start = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderLink(
                    Icons.Rounded.Schedule,
                    tr("Pendientes", "Pending", "En attente", "Ausstehend", "In attesa", "保留中") + if (pendingCount > 0) " · $pendingCount" else "",
                    onPending,
                )
                HeaderLink(Icons.Rounded.WorkspacePremium, "Premium", onPremium)
            }
        }
    }
}

private fun remainingShort(n: Int, monthly: Boolean): String = when {
    monthly && n == 1 -> tr("te queda 1 pregunta este mes", "1 question left this month", "1 question restante ce mois-ci", "noch 1 Frage diesen Monat", "ti resta 1 domanda questo mese", "今月残り 1 回")
    monthly -> tr("te quedan $n preguntas este mes", "$n questions left this month", "$n questions restantes ce mois-ci", "noch $n Fragen diesen Monat", "ti restano $n domande questo mese", "今月残り $n 回")
    n == 1 -> tr("te queda 1 pregunta hoy", "1 question left today", "1 question restante", "noch 1 Frage heute", "ti resta 1 domanda", "残り 1 回")
    else -> tr("te quedan $n preguntas hoy", "$n questions left today", "$n questions restantes", "noch $n Fragen heute", "ti restano $n domande", "残り $n 回")
}

@Composable
private fun HeaderLink(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

internal fun privacyNote(): String = tr(
    "Tus peticiones las procesa una IA (Claude). No escribas contraseñas ni datos sensibles.",
    "Your requests are processed by an AI (Claude). Don’t type passwords or sensitive data.",
    "Tes demandes sont traitées par une IA (Claude). N’écris ni mots de passe ni données sensibles.",
    "Deine Anfragen verarbeitet eine KI (Claude). Gib keine Passwörter oder sensiblen Daten ein.",
    "Le tue richieste sono elaborate da un’IA (Claude). Non scrivere password o dati sensibili.",
    "リクエストは AI（Claude）が処理します。パスワードや機密情報は入力しないでください。",
)

internal val privacyIcon: ImageVector get() = Icons.Rounded.Lock

/**
 * Peticiones pendientes (avisos inteligentes, cosas programadas y fechas vigiladas), con tarjetas ilustradas como las de
 * la agenda. Cada una se puede cancelar.
 */
@Composable
internal fun PendingScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val version by PendingRequests.version.collectAsStateWithLifecycle()
    var items by remember { mutableStateOf(PendingRequests.list(context)) }
    LaunchedEffect(version) { items = PendingRequests.list(context) }
    var confirm by remember { mutableStateOf<PendingItem?>(null) }
    androidx.activity.compose.BackHandler(onBack = onClose)
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().background(AiPurple)) {
                Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Volver", "Back", "Retour", "Zurück", "Indietro", "戻る"), tint = Color.White)
                    }
                    Column {
                        Text(tr("Peticiones pendientes", "Pending requests", "Demandes en attente", "Offene Anfragen", "Richieste in attesa", "保留中のリクエスト"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            tr("Lo que el asistente hará por ti", "What the assistant will do for you", "Ce que l’assistant fera pour toi", "Was der Assistent für dich erledigt", "Cosa farà l’assistente per te", "アシスタントがこれから行うこと"),
                            color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                        )
                    }
                }
            }
            if (items.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AiBadge(size = 64.dp)
                    Spacer(Modifier.size(16.dp))
                    Text(
                        tr(
                            "No hay nada pendiente. Pídeme, por ejemplo, «avísame mañana si llueve» o «abre La 1 a las 7».",
                            "Nothing pending. Try “tell me tomorrow if it rains” or “open the news at 7”.",
                            "Rien en attente. Essaie « préviens-moi demain s’il pleut » ou « ouvre les infos à 7 h ».",
                            "Nichts offen. Probiere „sag mir morgen, ob es regnet“ oder „öffne um 7 die Nachrichten“.",
                            "Niente in attesa. Prova «avvisami domani se piove» o «apri le notizie alle 7».",
                            "保留中のものはありません。「明日雨なら教えて」「7時にニュースを開いて」などと頼んでみてください。",
                        ),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp),
                ) {
                    items(items, key = { "${it.kind}-${it.id}" }) { item -> PendingCard(
                            item,
                            onOpen = {
                                runCatching {
                                    context.startActivity(AiNoticeActivity.intent(context, item.title, item.detail, notificationId = -1))
                                }
                            },
                            onCancel = { confirm = item },
                        ) }
                }
            }
        }
    }
    confirm?.let { item ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(tr("¿Cancelar esta petición?", "Cancel this request?", "Annuler cette demande ?", "Diese Anfrage abbrechen?", "Annullare questa richiesta?", "このリクエストを取り消しますか？")) },
            text = { Text(item.title) },
            confirmButton = {
                TextButton(onClick = {
                    PendingRequests.cancel(context, item)
                    confirm = null
                }) { Text(tr("Cancelar petición", "Cancel request", "Annuler la demande", "Anfrage abbrechen", "Annulla richiesta", "取り消す"), style = MaterialTheme.typography.titleMedium) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(tr("Mantener", "Keep", "Garder", "Behalten", "Mantieni", "残す"), style = MaterialTheme.typography.titleMedium) }
            },
        )
    }
}

private val PendingInk = Color(0xFF1B2440)
private val PendingInkSoft = Color(0xFF39445E)

/** Tarjeta como las de la agenda: el dibujo del tema a la derecha, fundido con el color de fondo hacia el texto. */
@Composable
private fun PendingCard(item: PendingItem, onOpen: () -> Unit, onCancel: () -> Unit) {
    val art = item.art.style()
    val fill = art.background
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(fill).clickable(onClick = onOpen)) {
        Box(Modifier.matchParentSize()) {
            Image(
                painterResource(art.image),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.62f),
            )
            Box(
                Modifier.fillMaxSize().background(
                    // Fondo liso bajo todo el texto; el dibujo solo asoma en el borde derecho, detrás del botón de cancelar.
                    Brush.horizontalGradient(
                        0f to fill, 0.6f to fill, 0.72f to fill.copy(alpha = 0.88f), 0.86f to fill.copy(alpha = 0.45f), 1f to fill.copy(alpha = 0.2f),
                    ),
                ),
            )
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 104.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val kind = when (item.kind) {
                    PendingItem.Kind.SMART -> tr("Aviso inteligente", "Smart alert", "Alerte intelligente", "Smarter Hinweis", "Avviso intelligente", "スマート通知")
                    PendingItem.Kind.OPEN -> tr("Programado", "Scheduled", "Programmé", "Geplant", "Programmato", "予約")
                    PendingItem.Kind.WATCH -> tr("Fecha vigilada", "Watched date", "Date surveillée", "Beobachtetes Datum", "Data seguita", "見守り中の日付")
                    PendingItem.Kind.REMINDER -> tr("Aviso", "Reminder", "Rappel", "Erinnerung", "Promemoria", "通知")
                }
                Text(kind.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AiPurple, letterSpacing = 0.8.sp)
                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PendingInk, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.8f))
                Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = PendingInkSoft, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.8f))
            }
            Box(
                Modifier.padding(6.dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)).clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "取り消す"), tint = PendingInk)
            }
        }
    }
}

