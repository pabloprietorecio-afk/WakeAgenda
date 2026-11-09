package com.wakeagenda.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.tutor.TutorResult
import com.wakeagenda.app.tutor.TutorService
import com.wakeagenda.app.tutor.TutorTopics
import kotlinx.coroutines.delay

/**
 * Icono de tutor: abre una ficha con quién o qué es el tema de la pregunta (personaje, hecho, libro, película…).
 * No se pinta si la pregunta no tiene nada que explicar (cálculo, lógica, lengua).
 *
 * [answered] indica si ya se ha respondido: hasta entonces la ficha no usa la respuesta correcta para no chafar la
 * pregunta. [onOpenChange] avisa de que la ficha se abre o se cierra, para que la pantalla no pase de pregunta mientras se lee.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorButton(
    question: Question,
    answered: Boolean,
    modifier: Modifier = Modifier,
    onOpenChange: (Boolean) -> Unit = {},
) {
    if (TutorTopics.candidates(question).isEmpty()) return
    var open by remember(question.text) { mutableStateOf(false) }
    // Un temblor suave y breve, repetido cada pocos segundos, para llamar la atención hasta que se abre la ficha.
    var seen by remember(question.text) { mutableStateOf(false) }
    val shake = remember(question.text) { Animatable(0f) }
    LaunchedEffect(question.text, seen) {
        if (seen) {
            shake.snapTo(0f)
            return@LaunchedEffect
        }
        delay(900)
        while (true) {
            for (target in listOf(-9f, 9f, -7f, 7f, -4f, 4f, 0f)) shake.animateTo(target, tween(55, easing = LinearEasing))
            delay(3_500)
        }
    }
    IconButton(
        onClick = {
            open = true
            seen = true
            onOpenChange(true)
        },
        modifier = modifier
            .size(52.dp)
            .graphicsLayer { rotationZ = shake.value }
            .semantics { contentDescription = tr(
                "Tutor: qué o quién es el tema de la pregunta",
                "Tutor: who or what the question is about",
                "Tuteur\u00A0: de qui ou de quoi parle la question",
                "Tutor: Worum oder um wen es in der Frage geht",
                "Tutor: di chi o di cosa parla la domanda",
                "チューター：質問の人物や事柄について",
            ) },
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            contentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(28.dp))
    }
    if (open) {
        // Si la pregunta cambia o la pantalla se va con la ficha abierta, se avisa del cierre para no dejar la partida en pausa.
        DisposableEffect(question.text) { onDispose { onOpenChange(false) } }
        ModalBottomSheet(
            onDismissRequest = {
                open = false
                onOpenChange(false)
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            TutorContent(question, answered)
        }
    }
}

@Composable
private fun TutorContent(question: Question, answered: Boolean) {
    val result by produceState<TutorResult?>(initialValue = null, question.text, answered) {
        value = null
        value = TutorService.explain(question, answered)
    }
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Text(tr(
                "Tutor",
                "Tutor",
                "Tuteur",
                "Tutor",
                "Tutor",
                "チューター",
            ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
        when (val r = result) {
            null -> Row(
                Modifier.fillMaxWidth().padding(vertical = 28.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            }
            is TutorResult.Found -> {
                val info = r.info
                Text(info.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                if (info.description.isNotBlank()) {
                    Text(
                        info.description.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (info.aboutAnswer) {
                    Text(
                        tr(
                            "Esta ficha es de la respuesta correcta.",
                            "This card is about the correct answer.",
                            "Cette fiche concerne la bonne réponse.",
                            "Diese Karte bezieht sich auf die richtige Antwort.",
                            "Questa scheda riguarda la risposta corretta.",
                            "このカードは正解についての説明です。",
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    info.extract,
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 18.sp,
                    lineHeight = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                BigButton(
                    text = tr(
                        "Leer más en Wikipedia",
                        "Read more on Wikipedia",
                        "En savoir plus sur Wikipédia",
                        "Mehr auf Wikipedia lesen",
                        "Leggi di più su Wikipedia",
                        "Wikipedia で詳しく読む",
                    ),
                    onClick = { runCatching { uriHandler.openUri(info.url) } },
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    tr(
                        "Fuente: Wikipedia (CC BY-SA)",
                        "Source: Wikipedia (CC BY-SA)",
                        "Source\u00A0: Wikipédia (CC BY-SA)",
                        "Quelle: Wikipedia (CC BY-SA)",
                        "Fonte: Wikipedia (CC BY-SA)",
                        "出典：Wikipedia（CC BY-SA）",
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TutorResult.AnswerFirst -> Message(tr(
                "Responde primero y te cuento quién o qué es, para no chafarte la pregunta.",
                "Answer first and I'll tell you who or what it is, so I don't spoil the question.",
                "Réponds d’abord et je te dirai de qui ou de quoi il s’agit, pour ne pas gâcher la question.",
                "Antworte zuerst, dann verrate ich dir, wer oder was es ist – so verderbe ich dir die Frage nicht.",
                "Rispondi prima e ti dirò di chi o di cosa si tratta, così non ti rovino la domanda.",
                "先に答えてください。答えた後で、誰・何についての質問かを教えます（ネタばれ防止のため）。",
            ))
            TutorResult.NotFound -> Message(tr(
                "No tengo una ficha fiable sobre este tema. Prefiero no inventarla.",
                "I don't have a reliable card on this topic, and I'd rather not make one up.",
                "Je n’ai pas de fiche fiable sur ce sujet et je préfère ne pas en inventer une.",
                "Zu diesem Thema habe ich keine verlässliche Karte und möchte mir nichts ausdenken.",
                "Non ho una scheda affidabile su questo argomento e preferisco non inventarne una.",
                "このテーマについては信頼できるカードがなく、作り話はしたくありません。",
            ))
            TutorResult.Offline -> Message(tr(
                "No he podido consultar Wikipedia. Revisa la conexión e inténtalo de nuevo.",
                "I couldn't reach Wikipedia. Check your connection and try again.",
                "Je n’ai pas pu joindre Wikipédia. Vérifie ta connexion et réessaie.",
                "Ich konnte Wikipedia nicht erreichen. Prüfe deine Verbindung und versuche es erneut.",
                "Non è stato possibile raggiungere Wikipedia. Controlla la connessione e riprova.",
                "Wikipedia に接続できませんでした。接続を確認してもう一度お試しください。",
            ))
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}
