package com.wakeagenda.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.i18n.tr

/** Morado de todo lo que hace la IA, el mismo icono «IA» en toda la app. */
/** El lila del asistente de A Chess Way (mismo tono en las dos apps). */
val AiPurple = Color(0xFF5B48C8)
val AiPurpleLight = Color(0xFF8577E6)

/** Icono morado con «IA» (en inglés «AI»): marca los sitios donde interviene la inteligencia artificial. */
@Composable
fun AiBadge(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(Brush.linearGradient(listOf(AiPurpleLight, AiPurple))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            tr("IA", "AI", "IA", "KI", "IA", "AI"),
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.4f).sp,
            letterSpacing = 0.5.sp,
        )
    }
}

/**
 * Botón flotante del asistente IA, como el de A Chess Way: redondo, lila, con destellos, abajo a la derecha y encima de
 * la barra, en todas las pantallas. Se puede arrastrar a donde se quiera y el sitio se recuerda. Se esconde mientras el
 * teclado está abierto.
 */
@androidx.compose.runtime.Composable
fun AiFab(bottomOffset: Dp, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = androidx.compose.runtime.remember { context.getSharedPreferences("wakeagenda_ai_fab", android.content.Context.MODE_PRIVATE) }
    val imeOpen = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    if (imeOpen) return
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        // Del tamaño del de A Chess Way: visible pero sin tapar contenido.
        val side = 52.dp
        val sidePx = with(density) { side.toPx() }
        val margin = with(density) { 14.dp.toPx() }
        val maxX = (constraints.maxWidth - sidePx - margin).coerceAtLeast(margin)
        val top = with(density) { 40.dp.toPx() }
        val maxY = (constraints.maxHeight - sidePx - margin).coerceAtLeast(top)
        val defaultX = (constraints.maxWidth - sidePx - with(density) { 20.dp.toPx() }).coerceAtLeast(margin)
        val defaultY = (constraints.maxHeight - sidePx - with(density) { bottomOffset.toPx() }).coerceIn(top, maxY)
        val savedX = prefs.getFloat("x", -1f)
        val savedY = prefs.getFloat("y", -1f)
        var pos by androidx.compose.runtime.remember(constraints.maxWidth, constraints.maxHeight, bottomOffset) {
            androidx.compose.runtime.mutableStateOf(
                if (savedX >= 0f && savedY >= 0f) {
                    androidx.compose.ui.geometry.Offset((savedX * constraints.maxWidth).coerceIn(margin, maxX), (savedY * constraints.maxHeight).coerceIn(top, maxY))
                } else {
                    androidx.compose.ui.geometry.Offset(defaultX, defaultY)
                },
            )
        }
        val openAssistant = { context.startActivity(com.wakeagenda.app.assistant.AssistantActivity.intent(context)) }
        val label = tr("Asistente IA", "AI assistant", "Assistant IA", "KI-Assistent", "Assistente IA", "AI アシスタント")
        val version by com.wakeagenda.app.assistant.PendingRequests.version.collectAsStateWithLifecycle()
        var pending by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        androidx.compose.runtime.LaunchedEffect(version) {
            pending = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.wakeagenda.app.assistant.PendingRequests.count(context)
            }
        }
        val described = if (pending > 0) "$label · " + tr("$pending pendientes", "$pending pending", "$pending en attente", "$pending offen", "$pending in attesa", "保留 $pending 件") else label
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(pos.x.toInt(), pos.y.toInt()) }
                .size(side)
                // Un solo detector para tocar y arrastrar: si el dedo se mueve más que el umbral es un arrastre (y el
                // sitio se guarda); si no, al levantarlo es un toque y abre el asistente.
                .pointerInput(maxX, maxY) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragging = false
                        var travelled = androidx.compose.ui.geometry.Offset.Zero
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    prefs.edit()
                                        .putFloat("x", pos.x / constraints.maxWidth)
                                        .putFloat("y", pos.y / constraints.maxHeight)
                                        .apply()
                                } else {
                                    openAssistant()
                                }
                                change.consume()
                                break
                            }
                            val delta = change.position - change.previousPosition
                            travelled += delta
                            if (!dragging && travelled.getDistance() > viewConfiguration.touchSlop) dragging = true
                            if (dragging) {
                                pos = androidx.compose.ui.geometry.Offset((pos.x + delta.x).coerceIn(margin, maxX), (pos.y + delta.y).coerceIn(top, maxY))
                            }
                            change.consume()
                        }
                    }
                }
                .semantics {
                    contentDescription = described
                    role = androidx.compose.ui.semantics.Role.Button
                    onClick { openAssistant(); true }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .shadow(8.dp, androidx.compose.foundation.shape.CircleShape, ambientColor = AiPurple, spotColor = AiPurple)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Brush.linearGradient(listOf(AiPurpleLight, AiPurple))),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(27.dp),
                )
            }
            if (pending > 0) {
                // Numerito de peticiones pendientes, como los de los chats.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-2).dp)
                        .size(19.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color.White)
                        .padding(2.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color(0xFFE5484D)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (pending > 9) "9+" else pending.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

