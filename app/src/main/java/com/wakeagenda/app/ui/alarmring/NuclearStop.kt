package com.wakeagenda.app.ui.alarmring

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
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
import com.wakeagenda.app.i18n.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Rojo suavizado hacia naranja: sigue leyéndose como «parar», pero sin el rojo agresivo. */
private val StopRed = Color(0xFFE8613B)

/**
 * Botón STOP redondo: disco rojo con aro blanco, trébol de tres aspas y la cuenta atrás (3, 2, 1) en el centro.
 * Cada pulsación hace girar las aspas un tercio de vuelta; la tercera dispara [NuclearBlast].
 */
@Composable
fun NukeStopButton(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier, diameter: Dp = 104.dp) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "nukeStopPress",
    )
    // Un tercio de vuelta por cada pulsación ya hecha (3 → 0°, 2 → 120°, 1 → 240°).
    val spin by animateFloatAsState(
        targetValue = (3 - count).coerceAtLeast(0) * 120f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "nukeStopSpin",
    )
    val description = tr("Detener la alarma, pulsaciones restantes: $count", "Stop the alarm, taps left: $count")
    Box(
        modifier = modifier
            .size(diameter)
            .scale(press)
            .shadow(10.dp, CircleShape, ambientColor = Color(0x66E8613B), spotColor = Color(0x66E8613B))
            .semantics { contentDescription = description }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(diameter)) {
            val c = center
            val r = size.minDimension / 2f
            drawCircle(StopRed, r, c)
            drawCircle(Color.White, r * 0.885f, c, style = Stroke(width = r * 0.04f))
            withTransform({ rotate(spin, c) }) {
                listOf(240f, 120f, 0f).forEach { start ->
                    drawPath(blade(c, r * 0.40f, r * 0.76f, start, 60f), Color.White)
                }
            }
            drawCircle(Color.White, r * 0.30f, c)
        }
        val density = LocalDensity.current
        val numberSize = with(density) { (diameter * 0.26f).toSp() }
        val stopSize = with(density) { (diameter * 0.115f).toSp() }
        Text(count.toString(), color = StopRed, fontSize = numberSize, fontWeight = FontWeight.Black)
        Text(
            "STOP",
            color = Color.White,
            fontSize = stopSize,
            fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = diameter * 0.12f),
        )
    }
}

private fun blade(center: Offset, rIn: Float, rOut: Float, startDeg: Float, sweep: Float): Path = Path().apply {
    arcTo(Rect(center, rOut), startDeg, sweep, true)
    arcTo(Rect(center, rIn), startDeg + sweep, -sweep, false)
    close()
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
