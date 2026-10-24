package com.wakeagenda.app.ui.alarmring

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Finales posibles al pulsar STOP por tercera vez. Todos parten de la misma foto de la pantalla y la deshacen a su manera.
 */
enum class ScreenEffect { NUKE, COFFEE, BLACK_HOLE, GLASS, DUST, PAPER, WATER, BALLOON }

/** Lanza el efecto elegido sobre la foto de la pantalla; [origin] es el centro del botón STOP. Bloquea los toques mientras dura. */
@Composable
fun ScreenEffectOverlay(effect: ScreenEffect, snapshot: ImageBitmap, origin: Offset, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    when (effect) {
        ScreenEffect.NUKE -> NuclearBlast(snapshot, origin, onFinished, modifier)
        ScreenEffect.COFFEE -> CoffeeEffect(snapshot, onFinished, modifier)
        ScreenEffect.BLACK_HOLE -> BlackHoleEffect(snapshot, origin, onFinished, modifier)
        ScreenEffect.GLASS -> GlassEffect(snapshot, origin, onFinished, modifier)
        ScreenEffect.DUST -> DustEffect(snapshot, origin, onFinished, modifier)
        ScreenEffect.PAPER -> PaperEffect(snapshot, onFinished, modifier)
        ScreenEffect.WATER -> WaterEffect(snapshot, onFinished, modifier)
        ScreenEffect.BALLOON -> BalloonEffect(snapshot, onFinished, modifier)
    }
}

// --- Utilidades comunes -------------------------------------------------------------------------------

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - clamp01(x)).pow(3)
private fun easeIn(x: Float) = clamp01(x).pow(2)
private fun easeInOut(x: Float): Float { val c = clamp01(x); return c * c * (3f - 2f * c) }

/** Trozo rectangular de la foto de la pantalla con tres números al azar fijos para repartir movimientos. */
internal class FxTile(
    val sx: Int, val sy: Int, val w: Int, val h: Int,
    val cx: Float, val cy: Float,
    val r1: Float, val r2: Float, val r3: Float,
)

internal fun fxGrid(width: Int, height: Int, cols: Int, seed: Int): List<FxTile> {
    val rnd = Random(seed)
    val size = (width + cols - 1) / cols
    val rows = (height + size - 1) / size
    val out = ArrayList<FxTile>(cols * rows)
    for (row in 0 until rows) for (col in 0 until cols) {
        val x = col * size
        val y = row * size
        val w = min(size, width - x)
        val h = min(size, height - y)
        out += FxTile(x, y, w, h, x + w / 2f, y + h / 2f, rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat())
    }
    return out
}

private fun DrawScope.drawTile(img: ImageBitmap, t: FxTile, cx: Float, cy: Float, scale: Float, alpha: Float, rotDeg: Float = 0f) {
    if (alpha < 0.02f || scale < 0.03f) return
    val w = max(1, (t.w * scale).roundToInt())
    val h = max(1, (t.h * scale).roundToInt())
    val dst = IntOffset((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt())
    val src = IntOffset(t.sx, t.sy)
    val srcSize = IntSize(t.w, t.h)
    if (rotDeg == 0f) {
        drawImage(img, src, srcSize, dst, IntSize(w, h), alpha)
    } else {
        withTransform({ rotate(rotDeg, Offset(cx, cy)) }) { drawImage(img, src, srcSize, dst, IntSize(w, h), alpha) }
    }
}

/** Marco común: anima el tiempo, bloquea los toques, da un golpe háptico en [hapticAt] y avisa al terminar. */
@Composable
private fun EffectCanvas(
    totalSeconds: Float,
    hapticAt: Float?,
    onFinished: () -> Unit,
    modifier: Modifier,
    draw: DrawScope.(Float) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween((totalSeconds * 1000).toInt(), easing = LinearEasing))
        onFinished()
    }
    if (hapticAt != null) {
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay((hapticAt * 1000).toLong())
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    Canvas(
        modifier.pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        },
    ) { draw(progress.value * totalSeconds) }
}

private fun DrawScope.fadeToBlack(t: Float, from: Float, to: Float) {
    val a = clamp01((t - from) / (to - from))
    if (a > 0f) drawRect(Color.Black.copy(alpha = a))
}

// --- 1. Café ------------------------------------------------------------------------------------------

@Composable
private fun CoffeeEffect(snapshot: ImageBitmap, onFinished: () -> Unit, modifier: Modifier) {
    val tiles = remember(snapshot) { fxGrid(snapshot.width, snapshot.height, 14, 11) }
    EffectCanvas(4.0f, null, onFinished, modifier) { t ->
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2B1A12), Color(0xFF120805))))

        val cupW = w * 0.40f
        val cupH = cupW * 0.78f
        val cx = w / 2f
        val bottom = h * 0.62f
        val top = bottom - cupH
        val mouth = Offset(cx, top + cupW * 0.04f)
        val maxD = hypot(w, h)

        // Cada trozo sale cuando le toca y viaja en arco hasta la boca de la taza.
        val starts = FloatArray(tiles.size) { 0.35f + 1.2f * hypot(tiles[it].cx - mouth.x, tiles[it].cy - mouth.y) / maxD + tiles[it].r1 * 0.1f }
        val lives = FloatArray(tiles.size) { 0.8f + tiles[it].r2 * 0.4f }
        var arrived = 0
        for (i in tiles.indices) if (t >= starts[i] + lives[i]) arrived++
        val fill = clamp01(arrived.toFloat() / tiles.size)

        // Taza y platillo aparecen mientras la pantalla empieza a viajar.
        val cupA = easeOut((t - 0.2f) / 0.5f)
        val ivory = Color(0xFFF6EFE6).copy(alpha = cupA)
        val body = Path().apply {
            moveTo(cx - cupW / 2, top)
            lineTo(cx + cupW / 2, top)
            cubicTo(cx + cupW / 2, top + cupH * 0.55f, cx + cupW * 0.32f, bottom, cx, bottom)
            cubicTo(cx - cupW * 0.32f, bottom, cx - cupW / 2, top + cupH * 0.55f, cx - cupW / 2, top)
            close()
        }
        drawOval(Color(0xFFE4D8C8).copy(alpha = cupA), Offset(cx - cupW * 0.64f, bottom - cupH * 0.05f), Size(cupW * 1.28f, cupH * 0.17f))
        drawArc(
            ivory, -90f, 180f, false,
            topLeft = Offset(cx + cupW / 2 - cupW * 0.08f, top + cupH * 0.16f),
            size = Size(cupW * 0.30f, cupH * 0.46f),
            style = Stroke(width = cupW * 0.075f),
        )
        drawPath(body, ivory)
        val level = bottom - cupH * (0.06f + 0.84f * easeInOut(fill))
        clipPath(body) {
            drawRect(Color(0xFF5A331E).copy(alpha = cupA), Offset(0f, level), Size(w, bottom - level + 40f))
            drawOval(Color(0xFF7A4A2B).copy(alpha = cupA), Offset(cx - cupW / 2, level - cupW * 0.04f), Size(cupW, cupW * 0.08f))
        }
        drawOval(Color(0xFFD9CBB8).copy(alpha = cupA), Offset(cx - cupW / 2, top - cupW * 0.035f), Size(cupW, cupW * 0.07f), style = Stroke(width = cupW * 0.02f))

        for (i in tiles.indices) {
            val tile = tiles[i]
            val u = clamp01((t - starts[i]) / lives[i])
            if (u <= 0f) {
                drawTile(snapshot, tile, tile.cx, tile.cy, 1f, 1f)
            } else if (u < 1f) {
                val ctrl = Offset(mix(tile.cx, mouth.x, 0.5f), min(tile.cy, mouth.y) - h * 0.16f)
                val e = easeInOut(u)
                val a = 1f - e
                val x = a * a * tile.cx + 2 * a * e * ctrl.x + e * e * mouth.x
                val y = a * a * tile.cy + 2 * a * e * ctrl.y + e * e * mouth.y
                drawTile(snapshot, tile, x, y, mix(1f, 0.12f, easeIn(u)), if (u < 0.9f) 1f else 1f - (u - 0.9f) / 0.1f)
            }
        }

        // Vapor: tres hilos ondulantes que suben cuando la taza está casi llena.
        val steam = easeInOut((fill - 0.55f) / 0.4f) * (1f - clamp01((t - 3.2f) / 0.6f))
        if (steam > 0f) {
            for (k in 0..2) {
                val x0 = cx + (k - 1) * cupW * 0.22f
                val p = Path().apply {
                    moveTo(x0, top - 14f)
                    for (j in 1..26) {
                        val f = j / 26f
                        lineTo(
                            x0 + sin(j * 0.38f + t * 2.3f + k * 1.7f) * cupW * 0.07f * (0.3f + 1.2f * f),
                            top - 14f - f * h * 0.22f,
                        )
                    }
                }
                drawPath(p, Color.White.copy(alpha = 0.32f * steam * (1f - 0.15f * k)), style = Stroke(width = cupW * 0.04f, cap = StrokeCap.Round))
            }
        }
        fadeToBlack(t, 3.3f, 4.0f)
    }
}

// --- 2. Agujero negro ---------------------------------------------------------------------------------

@Composable
private fun BlackHoleEffect(snapshot: ImageBitmap, origin: Offset, onFinished: () -> Unit, modifier: Modifier) {
    val tiles = remember(snapshot) { fxGrid(snapshot.width, snapshot.height, 16, 23) }
    EffectCanvas(3.8f, 1.3f, onFinished, modifier) { t ->
        val maxR = hypot(size.width, size.height)
        drawRect(Color.Black)
        for (tile in tiles) {
            val dx = tile.cx - origin.x
            val dy = tile.cy - origin.y
            val r0 = hypot(dx, dy)
            val th0 = atan2(dy, dx)
            val start = 0.3f + 1.4f * (r0 / maxR) + tile.r1 * 0.12f
            val u = clamp01((t - start) / (1.0f + tile.r2 * 0.5f))
            if (u <= 0f) {
                drawTile(snapshot, tile, tile.cx, tile.cy, 1f, 1f)
            } else if (u < 1f) {
                val e = u * u
                val r = r0 * (1f - e)
                val th = th0 + (2.4f + tile.r3 * 1.6f) * e
                drawTile(
                    snapshot, tile,
                    origin.x + cos(th) * r, origin.y + sin(th) * r,
                    1f - 0.9f * e, if (e < 0.75f) 1f else 1f - (e - 0.75f) / 0.25f,
                    rotDeg = (th - th0) * 57.2958f,
                )
            }
        }
        // Disco negro con halo de acreción: crece al empezar, se encoge al final.
        val grow = easeOut((t - 0.2f) / 1.4f)
        val shrink = 1f - easeIn((t - 3.0f) / 0.5f)
        val rBh = maxR * 0.085f * grow * shrink
        if (rBh > 1f) {
            val ring = rBh * 1.9f
            drawCircle(
                Brush.radialGradient(
                    0f to Color.Transparent,
                    (rBh / ring) * 0.95f to Color.Transparent,
                    0.55f to Color(0xFFFFC66B).copy(alpha = 0.95f),
                    0.78f to Color(0xFFB04BD8).copy(alpha = 0.45f),
                    1f to Color.Transparent,
                    center = origin, radius = ring,
                ),
                radius = ring, center = origin,
            )
            drawCircle(Color.Black, rBh, origin)
            drawCircle(Color.White.copy(alpha = 0.55f), rBh * 1.02f, origin, style = Stroke(width = max(2f, rBh * 0.05f)))
        }
        // Destello final cuando se cierra.
        val pop = clamp01((t - 3.45f) / 0.12f) * (1f - clamp01((t - 3.57f) / 0.2f))
        if (pop > 0f) drawCircle(Color.White.copy(alpha = pop), maxR * 0.03f * (1f + pop), origin)
    }
}

// --- 3. Cristal roto ----------------------------------------------------------------------------------

private class Shard(val path: Path, val cx: Float, val cy: Float, val start: Float, val vx: Float, val rot: Float)

@Composable
private fun GlassEffect(snapshot: ImageBitmap, origin: Offset, onFinished: () -> Unit, modifier: Modifier) {
    val w = snapshot.width.toFloat()
    val h = snapshot.height.toFloat()
    val maxD = hypot(w, h)
    val angles = 14
    val radii = floatArrayOf(0f, 0.10f, 0.22f, 0.40f, 0.66f, 1.4f)
    // Vértices de las grietas: cada rayo con su ángulo y cada anillo con su radio, ambos algo desordenados.
    val grid = remember(snapshot, origin) {
        val rnd = Random(5)
        Array(angles) { i ->
            val a = (i + rnd.nextFloat() * 0.5f) / angles * (2 * PI.toFloat())
            Array(radii.size) { k ->
                val r = radii[k] * maxD * (1f + (rnd.nextFloat() - 0.5f) * 0.25f * min(k, 1))
                val aj = a + (rnd.nextFloat() - 0.5f) * 0.06f * k
                Offset(origin.x + cos(aj) * r, origin.y + sin(aj) * r)
            }
        }
    }
    val shards = remember(grid) {
        val rnd = Random(9)
        val list = ArrayList<Shard>()
        for (i in 0 until angles) for (k in 0 until radii.size - 1) {
            val a = grid[i][k]; val b = grid[(i + 1) % angles][k]
            val c = grid[(i + 1) % angles][k + 1]; val d = grid[i][k + 1]
            val path = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
            val cx = (a.x + b.x + c.x + d.x) / 4f
            val cy = (a.y + b.y + c.y + d.y) / 4f
            val dist = hypot(cx - origin.x, cy - origin.y)
            list += Shard(path, cx, cy, 0.85f + 0.55f * min(1f, dist / maxD) + rnd.nextFloat() * 0.18f, (rnd.nextFloat() - 0.5f) * 260f, (rnd.nextFloat() - 0.5f) * 2.4f)
        }
        list
    }
    EffectCanvas(3.4f, 0.05f, onFinished, modifier) { t ->
        drawRect(Color.Black)
        val full = IntSize(snapshot.width, snapshot.height)
        val crack = easeOut(t / 0.55f)
        // Pequeño temblor del golpe al romperse.
        val amp = if (t < 0.85f) 9f * (1f - t / 0.85f) else 0f
        withTransform({ translate(sin(t * 90f) * amp, cos(t * 77f) * amp) }) {
            for (s in shards) {
                val tau = max(0f, t - s.start)
                if (tau <= 0f) {
                    clipPath(s.path) { drawImage(snapshot, IntOffset.Zero, full, IntOffset.Zero, full) }
                } else {
                    val dy = 0.5f * 3.3f * h * tau * tau
                    if (s.cy + dy < h * 2f) {
                        withTransform({
                            translate(s.vx * tau, dy)
                            rotate(s.rot * tau * 57.2958f, Offset(s.cx, s.cy))
                        }) { clipPath(s.path) { drawImage(snapshot, IntOffset.Zero, full, IntOffset.Zero, full) } }
                    }
                }
            }
            // Grietas: rayos que crecen desde el golpe y anillos irregulares que los unen.
            if (t < 0.95f) {
                val fade = 1f - clamp01((t - 0.75f) / 0.2f)
                for (i in 0 until angles) {
                    val p = Path().apply {
                        moveTo(grid[i][0].x, grid[i][0].y)
                        val reach = crack * (radii.size - 1)
                        for (k in 1 until radii.size) {
                            val f = clamp01(reach - (k - 1))
                            if (f <= 0f) break
                            val a = grid[i][k - 1]; val b = grid[i][k]
                            lineTo(mix(a.x, b.x, f), mix(a.y, b.y, f))
                        }
                    }
                    drawPath(p, Color.White.copy(alpha = 0.9f * fade), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                    drawPath(p, Color.Black.copy(alpha = 0.35f * fade), style = Stroke(width = 1.2f))
                }
                for (k in 2..3) {
                    if (crack * (radii.size - 1) > k) {
                        val ring = Path().apply {
                            moveTo(grid[0][k].x, grid[0][k].y)
                            for (i in 1..angles) lineTo(grid[i % angles][k].x, grid[i % angles][k].y)
                        }
                        drawPath(ring, Color.White.copy(alpha = 0.65f * fade), style = Stroke(width = 2.2f))
                    }
                }
            }
        }
        val hit = (1f - clamp01((t - 0.05f) / 0.18f)) * clamp01(t / 0.03f)
        if (hit > 0f) drawCircle(Color.White.copy(alpha = hit), 70f * (1f + (1f - hit)), origin)
    }
}

// --- 4. Polvo -----------------------------------------------------------------------------------------

@Composable
private fun DustEffect(snapshot: ImageBitmap, origin: Offset, onFinished: () -> Unit, modifier: Modifier) {
    val tiles = remember(snapshot) { fxGrid(snapshot.width, snapshot.height, 22, 31) }
    EffectCanvas(3.8f, null, onFinished, modifier) { t ->
        val maxD = hypot(size.width, size.height)
        drawRect(Color.Black)
        for (tile in tiles) {
            val dist = hypot(tile.cx - origin.x, tile.cy - origin.y)
            val start = 0.25f + 1.5f * (dist / maxD) + tile.r1 * 0.3f
            val u = clamp01((t - start) / (1.2f + tile.r2 * 0.6f))
            if (u <= 0f) {
                drawTile(snapshot, tile, tile.cx, tile.cy, 1f, 1f)
            } else if (u < 1f) {
                val e = easeOut(u)
                // El viento arrastra la arena hacia arriba a la izquierda, con vaivén.
                val x = tile.cx - (110f + 480f * tile.r3) * e + sin(u * 9f + tile.r1 * 6f) * 14f * u
                val y = tile.cy - (50f + 280f * tile.r2) * e
                drawTile(snapshot, tile, x, y, 1f - 0.85f * e, (1f - u).pow(1.2f), rotDeg = tile.r3 * 40f * e)
            }
        }
    }
}

// --- 5. Papel arrugado --------------------------------------------------------------------------------

@Composable
private fun PaperEffect(snapshot: ImageBitmap, onFinished: () -> Unit, modifier: Modifier) {
    val tiles = remember(snapshot) { fxGrid(snapshot.width, snapshot.height, 12, 41) }
    val creases = remember { val r = Random(3); List(22) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    EffectCanvas(3.5f, 1.45f, onFinished, modifier) { t ->
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1A1F27), Color(0xFF0B0E12))))

        // Papelera abajo a la derecha.
        val binA = easeOut((t - 0.8f) / 0.5f)
        val bx = w * 0.78f
        val by = h * 0.80f
        val binW = w * 0.26f
        val binH = binW * 1.15f
        val squash = if (t in 2.55f..2.95f) 1f - 0.07f * sin((t - 2.55f) / 0.4f * PI.toFloat()) else 1f
        if (binA > 0f) {
            withTransform({ scale(1f, squash, Offset(bx, by + binH)) }) {
                val body = Path().apply {
                    moveTo(bx - binW / 2, by); lineTo(bx + binW / 2, by)
                    lineTo(bx + binW * 0.38f, by + binH); lineTo(bx - binW * 0.38f, by + binH); close()
                }
                drawPath(body, Color(0xFF55657A).copy(alpha = binA))
                for (k in -1..1) {
                    drawLine(Color(0xFF3C4A5C).copy(alpha = binA), Offset(bx + k * binW * 0.22f, by + binH * 0.12f), Offset(bx + k * binW * 0.18f, by + binH * 0.9f), strokeWidth = binW * 0.035f, cap = StrokeCap.Round)
                }
                drawOval(Color(0xFF7C8DA3).copy(alpha = binA), Offset(bx - binW * 0.55f, by - binW * 0.06f), Size(binW * 1.1f, binW * 0.12f))
            }
        }

        // Fase 1: la pantalla se encoge y se arruga hacia el centro.
        val p1 = easeInOut(t / 1.3f)
        if (t < 1.55f) {
            val s = mix(1f, 0.16f, p1)
            for (tile in tiles) {
                val x = c.x + (tile.cx - c.x) * s + (tile.r1 - 0.5f) * tile.w * 0.9f * p1
                val y = c.y + (tile.cy - c.y) * s + (tile.r2 - 0.5f) * tile.h * 0.9f * p1
                drawTile(snapshot, tile, x, y, s * (1f + 0.25f * p1), 1f - clamp01((t - 1.15f) / 0.4f), rotDeg = (tile.r3 - 0.5f) * 70f * p1)
            }
            // Dobleces: líneas claras y oscuras que van apareciendo sobre el papel.
            val half = Offset(w * 0.5f * mix(1f, 0.16f, p1), h * 0.5f * mix(1f, 0.16f, p1))
            for (cr in creases) {
                val a = Offset(c.x - half.x + cr[0] * half.x * 2, c.y - half.y + cr[1] * half.y * 2)
                val b = Offset(c.x - half.x + cr[2] * half.x * 2, c.y - half.y + cr[3] * half.y * 2)
                val al = 0.38f * p1 * (1f - clamp01((t - 1.15f) / 0.4f))
                drawLine(Color.Black.copy(alpha = al), a, b, strokeWidth = 3f)
                drawLine(Color.White.copy(alpha = al * 0.7f), a + Offset(3f, 3f), b + Offset(3f, 3f), strokeWidth = 2f)
            }
        }

        // Fase 2: la bola de papel sale lanzada en arco y cae en la papelera.
        val ballA = clamp01((t - 1.15f) / 0.4f)
        if (ballA > 0f && t < 3.0f) {
            val rb = w * 0.13f
            val u = clamp01((t - 1.5f) / 1.1f)
            val x = mix(c.x, bx, u)
            val y = mix(c.y, by - rb * 0.3f, u) - 4f * h * 0.17f * u * (1f - u)
            val fall = clamp01((t - 2.6f) / 0.35f)
            val rr = rb * mix(1f, 0.82f, u) * (1f - fall)
            if (rr > 1f) {
                withTransform({ rotate(u * 720f, Offset(x, y)) }) {
                    drawCircle(
                        Brush.radialGradient(0f to Color(0xFFFFFFFF), 0.7f to Color(0xFFD9DEE6), 1f to Color(0xFF9AA3B0), center = Offset(x - rr * 0.3f, y - rr * 0.3f), radius = rr * 1.5f),
                        radius = rr, center = Offset(x, y), alpha = ballA,
                    )
                    for (cr in creases.take(9)) {
                        val a = (cr[0] - 0.5f) * rr * 1.5f
                        val b = (cr[1] - 0.5f) * rr * 1.5f
                        drawLine(Color(0xFF5B6574).copy(alpha = 0.55f * ballA), Offset(x + a, y + b), Offset(x + (cr[2] - 0.5f) * rr * 1.5f, y + (cr[3] - 0.5f) * rr * 1.5f), strokeWidth = 2.5f, cap = StrokeCap.Round)
                    }
                }
            }
        }
        fadeToBlack(t, 3.0f, 3.5f)
    }
}

// --- 6. Agua ------------------------------------------------------------------------------------------

@Composable
private fun WaterEffect(snapshot: ImageBitmap, onFinished: () -> Unit, modifier: Modifier) {
    val bubbles = remember { val r = Random(8); List(46) { floatArrayOf(r.nextFloat(), r.nextFloat(), 6f + r.nextFloat() * 20f, 0.4f + r.nextFloat()) } }
    EffectCanvas(4.2f, null, onFinished, modifier) { t ->
        val w = size.width
        val h = size.height
        drawRect(Color.Black)
        // El nivel sube hasta cubrirlo todo, se mantiene un instante y se vacía por abajo.
        val level = when {
            t < 0.2f -> 0f
            t < 2.0f -> easeInOut((t - 0.2f) / 1.8f) * 1.1f
            t < 2.4f -> 1.1f
            t < 3.9f -> (1f - easeInOut((t - 2.4f) / 1.5f)) * 1.1f
            else -> 0f
        }
        val waterY = h * (1f - level)
        val full = IntSize(snapshot.width, snapshot.height)
        if (t < 2.4f) {
            // Por encima del agua, la pantalla intacta; por debajo, con ondulación horizontal.
            clipPath(Path().apply { addRect(Rect(0f, 0f, w, waterY.coerceIn(0f, h))) }) { drawImage(snapshot, IntOffset.Zero, full, IntOffset.Zero, full) }
            val strips = 48
            val sh = snapshot.height / strips + 1
            for (i in 0 until strips) {
                val sy = i * snapshot.height / strips
                val dy = sy * h / snapshot.height
                if (dy + sh < waterY) continue
                val dx = sin(i * 0.55f + t * 4f) * 16f
                drawImage(
                    snapshot, IntOffset(0, sy), IntSize(snapshot.width, min(sh, snapshot.height - sy)),
                    IntOffset(dx.roundToInt(), sy), IntSize(snapshot.width, min(sh, snapshot.height - sy)),
                )
            }
        }
        if (level > 0f) {
            val wave = Path().apply {
                moveTo(0f, h + 10f); lineTo(0f, waterY)
                var x = 0f
                while (x <= w + 24f) { lineTo(x, waterY + sin(x * 0.018f + t * 5f) * 14f + sin(x * 0.041f - t * 3f) * 6f); x += 24f }
                lineTo(w, h + 10f); close()
            }
            val dark = if (t < 2.4f) 0.55f + 0.4f * clamp01((t - 1.2f) / 0.8f) else 0.95f
            drawPath(wave, Brush.verticalGradient(listOf(Color(0xFF4FC3F7).copy(alpha = dark * 0.85f), Color(0xFF0D47A1).copy(alpha = dark)), startY = max(0f, waterY), endY = h))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(0f, waterY), Offset(w, waterY), strokeWidth = 3f)
            for (b in bubbles) {
                val prog = (t * 0.28f * b[3] + b[1]) % 1f
                val by = h - prog * h
                if (by > waterY) drawCircle(Color.White.copy(alpha = 0.35f), b[2], Offset(b[0] * w + sin(t * 3f + b[1] * 9f) * 14f, by), style = Stroke(width = 2.5f))
            }
        }
        fadeToBlack(t, 3.85f, 4.2f)
    }
}

// --- 7. Globo -----------------------------------------------------------------------------------------

@Composable
private fun BalloonEffect(snapshot: ImageBitmap, onFinished: () -> Unit, modifier: Modifier) {
    val tiles = remember(snapshot) { fxGrid(snapshot.width, snapshot.height, 14, 53) }
    val confetti = remember {
        val r = Random(61)
        val palette = listOf(Color(0xFFFF5A5F), Color(0xFFFFC145), Color(0xFF3DDC97), Color(0xFF4FA3FF), Color(0xFFB36BFF), Color(0xFFFF8FD1))
        List(170) {
            val a = r.nextFloat() * 2f * PI.toFloat()
            val v = 350f + r.nextFloat() * 1500f
            floatArrayOf(cos(a) * v, sin(a) * v - 300f, r.nextFloat() * 6f, 10f + r.nextFloat() * 14f, r.nextInt(palette.size).toFloat()) to palette
        }
    }
    val pop = 1.6f
    EffectCanvas(3.5f, pop, onFinished, modifier) { t ->
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF151A33), Color(0xFF080A16))))
        if (t < pop) {
            // Inflado: la pantalla se redondea hasta ser un óvalo, crece y tiembla cada vez más.
            val p = easeIn(t / pop)
            val s = 1f + 0.20f * p + sin(t * 34f) * 0.012f * p
            val corner = min(w, h) * mix(0.04f, 0.5f, easeOut(t / pop))
            withTransform({ scale(s, s * (1f + 0.04f * sin(t * 21f) * p), c) }) {
                val shape = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(corner))) }
                clipPath(shape) {
                    drawImage(snapshot, IntOffset.Zero, IntSize(snapshot.width, snapshot.height), IntOffset.Zero, IntSize(snapshot.width, snapshot.height))
                    drawRect(Brush.radialGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.38f * p), center = c, radius = hypot(w, h) * 0.5f))
                    drawOval(Color.White.copy(alpha = 0.30f * p), Offset(w * 0.12f, h * 0.06f), Size(w * 0.22f, h * 0.1f))
                }
            }
        } else {
            val tau = t - pop
            val sEnd = 1.2f
            for (tile in tiles) {
                val ox = c.x + (tile.cx - c.x) * sEnd
                val oy = c.y + (tile.cy - c.y) * sEnd
                val a = atan2(tile.cy - c.y, tile.cx - c.x) + (tile.r1 - 0.5f) * 0.5f
                val v = 600f + 900f * tile.r2
                val e = 1f - (1f - clamp01(tau / 1.0f)).pow(2)
                val u = clamp01(tau / (0.8f + tile.r3 * 0.4f))
                drawTile(snapshot, tile, ox + cos(a) * v * e, oy + sin(a) * v * e + 500f * tau * tau * 0.5f, sEnd * (1f - 0.6f * u), (1f - u).pow(1.3f), rotDeg = (tile.r3 - 0.5f) * 540f * e)
            }
            // Confeti con gravedad.
            for ((c5, palette) in confetti) {
                val x = c.x + c5[0] * tau
                val y = c.y + c5[1] * tau + 1400f * tau * tau * 0.5f
                val al = 1f - clamp01((t - 2.9f) / 0.6f)
                if (y < h + 40f && al > 0f) {
                    withTransform({ rotate((c5[2] * tau * 300f), Offset(x, y)) }) {
                        drawRect(palette[c5[4].toInt()].copy(alpha = al), Offset(x - c5[3] / 2, y - c5[3] / 4), Size(c5[3], c5[3] / 2f), style = Fill)
                    }
                }
            }
            val flash = (1f - clamp01(tau / 0.18f))
            if (flash > 0f) drawCircle(Color.White.copy(alpha = flash), min(w, h) * (0.3f + 0.4f * (1f - flash)), c)
        }
        fadeToBlack(t, 3.1f, 3.5f)
    }
}
