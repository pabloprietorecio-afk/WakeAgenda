package com.wakeagenda.app.ui.alarmring

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.i18n.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Naranja del botón: sigue leyéndose como «parar», pero sin el rojo agresivo. */
private val OrbTop = Color(0xFFFF9A4D)
private val OrbBottom = Color(0xFFF2702A)
private val OrbGlow = Color(0x66F2702A)

/**
 * Botón STOP plano: disco naranja liso con el mismo resplandor que los demás botones de la app, que late suavemente.
 * Tres esferas pequeñas giran a su alrededor y son las pulsaciones que quedan ([count]): con cada toque una se funde en
 * el centro. La última pulsación lanza el efecto final de la pantalla.
 */
@Composable
fun StopOrbButton(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier, diameter: Dp = 84.dp) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orbPress",
    )
    // Rebote del número en cada pulsación.
    val numberScale = remember { Animatable(1f) }
    LaunchedEffect(count) {
        numberScale.snapTo(1.25f)
        numberScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    val presence = List(3) { i ->
        animateFloatAsState(
            targetValue = if (count > i) 1f else 0f,
            animationSpec = tween(550, easing = FastOutSlowInEasing),
            label = "orbSat$i",
        )
    }
    val infinite = rememberInfiniteTransition(label = "orb")
    val orbit by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "orbit")
    val breath by infinite.animateFloat(
        1f, 1.035f,
        infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    val halo by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearOutSlowInEasing)), label = "halo")

    val satellite = diameter * 0.13f
    val orbitRadius = diameter * 0.5f + satellite * 0.5f + 7.dp
    val outer = (orbitRadius + satellite * 0.5f) * 2f
    val description = tr(
        "Detener la alarma, pulsaciones restantes: $count",
        "Stop the alarm, taps left: $count",
        "Arrêter l’alarme, appuis restants\u00A0: $count",
        "Wecker stoppen, verbleibende Tipps: $count",
        "Ferma la sveglia, tocchi rimasti: $count",
        "アラームを止める、残りタップ数：${count}",
    )
    Box(
        modifier = modifier
            .size(outer)
            .semantics { contentDescription = description }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(outer)) {
            val c = center
            val r = diameter.toPx() / 2f
            // Aro que se expande y se desvanece: invita a pulsar.
            drawCircle(OrbBottom.copy(alpha = 0.5f * (1f - halo)), r * (1f + 0.3f * halo), c, style = Stroke(width = 2.dp.toPx()))
            presence.forEachIndexed { i, p ->
                val v = p.value
                if (v > 0.01f) {
                    val angle = Math.toRadians((orbit + i * 120.0)).toFloat()
                    val dist = orbitRadius.toPx() * v
                    val sc = Offset(c.x + cos(angle) * dist, c.y + sin(angle) * dist)
                    val sr = satellite.toPx() / 2f * (0.3f + 0.7f * v)
                    drawCircle(
                        Brush.verticalGradient(listOf(OrbTop, OrbBottom), startY = sc.y - sr, endY = sc.y + sr),
                        sr, sc, alpha = v,
                    )
                }
            }
        }
        val density = LocalDensity.current
        val numberSize = with(density) { (diameter * 0.40f).toSp() }
        val stopSize = with(density) { (diameter * 0.125f).toSp() }
        Box(
            Modifier
                .size(diameter)
                .scale(press * breath)
                .shadow(10.dp, CircleShape, ambientColor = OrbGlow, spotColor = OrbGlow)
                .background(Brush.verticalGradient(listOf(OrbTop, OrbBottom)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    count.toString(),
                    color = Color.White,
                    fontSize = numberSize,
                    fontWeight = FontWeight.Black,
                    lineHeight = numberSize,
                    modifier = Modifier.scale(numberScale.value),
                )
                Text("STOP", color = Color.White, fontSize = stopSize, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            }
        }
    }
}

/** Tiempos y reparto de la explosión, sin dibujo para poder probarlos. Todos los tiempos en segundos. */
internal object BlastTimeline {
    const val TOTAL = 3.8f
    const val FLASH_START = 0.30f
    const val FLASH_PEAK = 0.50f
    const val FLASH_HOLD_END = 0.70f
    const val FLASH_END = 1.50f
    const val BLAST = 0.40f

    fun easeOut(x: Float): Float = 1f - (1f - x.coerceIn(0f, 1f)).pow(3)

    /** Opacidad del fogonazo blanco: sube, se mantiene un instante y se desvanece descubriendo la destrucción. */
    fun flashAlpha(t: Float): Float = when {
        t < FLASH_START -> 0f
        t < FLASH_PEAK -> ((t - FLASH_START) / (FLASH_PEAK - FLASH_START)).pow(2)
        t < FLASH_HOLD_END -> 1f
        t < FLASH_END -> 1f - easeOut((t - FLASH_HOLD_END) / (FLASH_END - FLASH_HOLD_END))
        else -> 0f
    }

    class Tile(
        val srcX: Int, val srcY: Int, val size: Int,
        val cx: Float, val cy: Float,
        val start: Float, val life: Float,
        val dx: Float, val dy: Float,
        val rot: Float,
    )

    /** Trozos de la pantalla: se deshacen según llega la onda de choque desde [origin], los más lejanos más tarde. */
    fun tiles(width: Int, height: Int, origin: Offset, seed: Int = 7, cols: Int = 16): List<Tile> {
        val rnd = Random(seed)
        val tile = (width + cols - 1) / cols
        val rows = (height + tile - 1) / tile
        val maxDist = hypot(width.toFloat(), height.toFloat())
        val out = ArrayList<Tile>(cols * rows)
        for (row in 0 until rows) for (col in 0 until cols) {
            val x = col * tile
            val y = row * tile
            val cx = x + tile / 2f
            val cy = y + tile / 2f
            val vx = cx - origin.x
            val vy = cy - origin.y
            val dist = hypot(vx, vy)
            val angle = kotlin.math.atan2(vy, vx) + (rnd.nextFloat() - 0.5f) * 0.7f
            val travel = maxDist * (0.16f + 0.34f * rnd.nextFloat())
            val start = BLAST + 0.15f + 0.9f * (dist / maxDist) + rnd.nextFloat() * 0.12f
            val life = 1.3f + rnd.nextFloat() * 0.9f
            val lift = -tile * (1f + 3f * rnd.nextFloat())
            out += Tile(
                x, y, tile, cx, cy, start, life,
                cos(angle) * travel, sin(angle) * travel + lift,
                (rnd.nextFloat() - 0.5f) * 2f * 4.5f,
            )
        }
        return out
    }
}

/**
 * Explosión que deshace la pantalla: carga y temblor, fogonazo blanco, bola de fuego y onda de choque desde el botón, y la
 * imagen de la pantalla ([snapshot]) rota en trozos que salen despedidos y se desvanecen hasta quedar en negro.
 * Al terminar llama a [onFinished]. Bloquea los toques mientras dura.
 */
@Composable
fun NuclearBlast(snapshot: ImageBitmap, origin: Offset, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    val tiles = remember(snapshot, origin) { BlastTimeline.tiles(snapshot.width, snapshot.height, origin) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween((BlastTimeline.TOTAL * 1000).toInt(), easing = LinearEasing))
        onFinished()
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((BlastTimeline.FLASH_START * 1000).toLong())
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    Canvas(
        modifier
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
    ) {
        val t = progress.value * BlastTimeline.TOTAL
        val maxDist = hypot(size.width, size.height)
        drawRect(Color.Black)

        // Temblor: crece durante la carga y se apaga tras el estallido.
        val amp = when {
            t < BlastTimeline.FLASH_START -> 7f * (t / BlastTimeline.FLASH_START)
            t < 1.2f -> 16f * (1f - (t - BlastTimeline.FLASH_START) / (1.2f - BlastTimeline.FLASH_START))
            else -> 0f
        }
        val shake = Offset(sin(t * 83f) * amp, cos(t * 71f) * amp)

        withTransform({ translate(shake.x, shake.y) }) {
            for (tile in tiles) {
                val u = ((t - tile.start) / tile.life).coerceIn(0f, 1f)
                val src = IntOffset(tile.srcX, tile.srcY)
                val srcSize = IntSize(
                    minOf(tile.size, snapshot.width - tile.srcX).coerceAtLeast(1),
                    minOf(tile.size, snapshot.height - tile.srcY).coerceAtLeast(1),
                )
                if (u <= 0f) {
                    drawImage(snapshot, src, srcSize, IntOffset(tile.srcX, tile.srcY), srcSize)
                } else {
                    val alpha = (1f - u).pow(1.4f)
                    if (alpha < 0.02f) continue
                    val e = BlastTimeline.easeOut(u)
                    val px = tile.cx + tile.dx * e
                    val py = tile.cy + tile.dy * e
                    withTransform({
                        translate(px, py)
                        rotate(tile.rot * e * 57.2958f, Offset.Zero)
                        scale(1f - 0.5f * u, 1f - 0.5f * u, Offset.Zero)
                    }) {
                        drawImage(
                            snapshot, src, srcSize,
                            IntOffset(-srcSize.width / 2, -srcSize.height / 2), srcSize,
                            alpha = alpha,
                        )
                    }
                }
            }
        }

        // Bola de fuego: blanco-amarillo en el centro, naranja y rojo en el borde, creciendo y enfriándose.
        if (t >= BlastTimeline.BLAST) {
            val p = (t - BlastTimeline.BLAST) / 2.2f
            val radius = max(1f, BlastTimeline.easeOut(p) * maxDist * 0.95f)
            val a = (1f - p).coerceIn(0f, 1f) * 0.9f
            if (a > 0f) {
                drawRect(
                    Brush.radialGradient(
                        0f to Color(0xFFFFF3C4).copy(alpha = a),
                        0.25f to Color(0xFFFFB02E).copy(alpha = a),
                        0.6f to Color(0xFFE5483B).copy(alpha = a * 0.7f),
                        1f to Color(0xFF3A0A06).copy(alpha = 0f),
                        center = origin,
                        radius = radius,
                    ),
                )
            }
            // Ondas de choque: dos anillos que se abren y se afinan.
            listOf(1.4f to 1.15f, 2.0f to 1.0f).forEachIndexed { i, (dur, reach) ->
                val q = ((t - BlastTimeline.BLAST - i * 0.18f) / dur).coerceIn(0f, 1f)
                if (q > 0f && q < 1f) {
                    drawCircle(
                        Color.White.copy(alpha = (1f - q) * (if (i == 0) 0.85f else 0.45f)),
                        radius = BlastTimeline.easeOut(q) * maxDist * reach,
                        center = origin,
                        style = Stroke(width = 4f + 26f * (1f - q)),
                    )
                }
            }
        }

        // Carga: un resplandor blanco crece sobre el botón antes del estallido.
        if (t < BlastTimeline.FLASH_START + 0.2f) {
            val g = (t / BlastTimeline.FLASH_START).coerceIn(0f, 1f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.9f * g), Color.White.copy(alpha = 0f)),
                    center = origin,
                    radius = 60f + 260f * g,
                ),
                radius = 60f + 260f * g,
                center = origin,
            )
        }

        val flash = BlastTimeline.flashAlpha(t)
        if (flash > 0f) drawRect(Color.White.copy(alpha = flash), size = Size(size.width, size.height))
    }
}
