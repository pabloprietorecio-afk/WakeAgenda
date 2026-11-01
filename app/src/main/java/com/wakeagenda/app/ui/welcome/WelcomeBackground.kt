package com.wakeagenda.app.ui.welcome

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.wakeagenda.app.ui.theme.LocalDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Colores pastel de las escenas: cada escena usa un tono suave y su versión más clara.
private val Peach = Color(0xFFFFCFA8)
private val PeachSoft = Color(0xFFFFE9D6)
private val Sky = Color(0xFFBBD7FF)
private val SkySoft = Color(0xFFDDEBFF)
private val Rose = Color(0xFFFFC2D4)
private val RoseSoft = Color(0xFFFFE3EC)
private val RoseDeep = Color(0xFFFFA9C4)
private val Mint = Color(0xFFBDEBD0)
private val MintSoft = Color(0xFFDDF6E7)
private val Lilac = Color(0xFFD3C6FF)
private val LilacSoft = Color(0xFFEBE5FF)
private val LilacDeep = Color(0xFFB9A6F5)
private val Butter = Color(0xFFFFE9A8)
private val ButterDeep = Color(0xFFFFD36B)

/** Segundos que dura cada escena y número de escenas: reloj, nube con lluvia, agenda, pregunta, regalo y amanecer. */
private const val SCENE_SECONDS = 5f
private const val SCENE_COUNT = 6

/** Cada escena se ve un poco más de lo que dura, para que la siguiente entre mientras la anterior se desvanece. */
private const val SCENE_VISIBLE = SCENE_SECONDS * 1.4f

/**
 * Fondo animado de la pantalla de bienvenida: una escena grande y muy suave, en colores pastel, que va
 * resumiendo lo que hace la app (despertador → tiempo → agenda → preguntas → regalos → amanecer) y se repite.
 * Es discreto a propósito: casi transparente y sin contrastes fuertes, para no molestar a la lectura.
 */
@Composable
fun WelcomeBackground(modifier: Modifier = Modifier, intensity: Float = 1f) {
    val dark = LocalDarkTheme.current
    val transition = rememberInfiniteTransition(label = "welcomeBackground")
    val time = transition.animateFloat(
        initialValue = 0f,
        targetValue = SCENE_COUNT * SCENE_SECONDS,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (SCENE_COUNT * SCENE_SECONDS * 1000).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "welcomeTime",
    )
    // En oscuro se baja la intensidad para que los pasteles brillen sin deslumbrar.
    val strength = (if (dark) 0.34f else 0.95f) * intensity

    Canvas(modifier) {
        val t = time.value
        drawDriftingBlobs(t, strength)

        val radius = min(size.width, size.height) * 0.46f
        val center = Offset(size.width / 2f, size.height * 0.40f)
        for (index in 0 until SCENE_COUNT) {
            // Segundos desde que empezó esta escena, contando la vuelta al principio del ciclo.
            val total = SCENE_COUNT * SCENE_SECONDS
            val elapsed = (t - index * SCENE_SECONDS + total) % total
            if (elapsed >= SCENE_VISIBLE) continue
            val u = elapsed / SCENE_VISIBLE
            val alpha = fadeEnvelope(u) * strength
            val zoom = 0.92f + 0.08f * smooth(u / 0.3f)
            withTransform({
                translate(center.x, center.y)
                scale(radius * zoom, radius * zoom, Offset.Zero)
            }) {
                when (index) {
                    0 -> clockScene(elapsed, alpha)
                    1 -> cloudScene(elapsed, alpha)
                    2 -> calendarScene(elapsed, alpha)
                    3 -> quizScene(elapsed, alpha)
                    4 -> giftScene(elapsed, alpha)
                    else -> sunriseScene(elapsed, alpha)
                }
            }
        }
    }
}

private fun smooth(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/** Aparece despacio al principio, se mantiene y se desvanece al final. */
private fun fadeEnvelope(u: Float): Float = smooth(u / 0.22f) * (1f - smooth((u - 0.78f) / 0.22f))

private fun Color.al(alpha: Float): Color = copy(alpha = alpha.coerceIn(0f, 1f))

/** Manchas de color enormes y borrosas que se mueven muy despacio detrás de todo, para dar profundidad. */
private fun DrawScope.drawDriftingBlobs(t: Float, strength: Float) {
    val w = size.width
    val h = size.height
    val angle = t * 2f * PI.toFloat() / (SCENE_COUNT * SCENE_SECONDS)
    val blobs = listOf(
        Triple(Peach, Offset(w * (0.2f + 0.08f * sin(angle)), h * (0.18f + 0.04f * cos(angle))), w * 0.7f),
        Triple(Sky, Offset(w * (0.85f + 0.06f * cos(angle)), h * (0.5f + 0.05f * sin(angle))), w * 0.8f),
        Triple(Lilac, Offset(w * (0.3f + 0.07f * cos(angle * 2f)), h * (0.88f + 0.03f * sin(angle * 2f))), w * 0.75f),
    )
    for ((color, center, radius) in blobs) {
        drawCircle(
            brush = Brush.radialGradient(listOf(color.al(0.55f * strength), Color.Transparent), center = center, radius = radius),
            radius = radius,
            center = center,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Escenas. Se dibujan en un cuadrado de -1 a 1 centrado en (0, 0); [lt] son los segundos desde que
// empezó la escena y [a] su transparencia (0 a 1).
// ---------------------------------------------------------------------------------------------

/** Despertador: esfera con agujas que giran y dos campanas que vibran al final. */
private fun DrawScope.clockScene(lt: Float, a: Float) {
    val ringing = smooth((lt - 2.4f) / 0.3f) * (1f - smooth((lt - 4.4f) / 0.3f))
    val shake = sin(lt * 36f) * 0.012f * ringing
    for (side in listOf(-1f, 1f)) {
        val bell = Offset(side * 0.52f + shake, -0.74f)
        drawCircle(PeachSoft.al(a), 0.17f, bell)
        drawCircle(Peach.al(a), 0.17f, bell, style = Stroke(0.045f))
        if (ringing > 0f) {
            drawArc(
                color = Peach.al(a * ringing),
                startAngle = if (side < 0f) 200f else -20f,
                sweepAngle = 40f,
                useCenter = false,
                topLeft = Offset(bell.x - 0.28f, bell.y - 0.28f),
                size = Size(0.56f, 0.56f),
                style = Stroke(0.035f, cap = StrokeCap.Round),
            )
        }
    }
    drawCircle(PeachSoft.al(a), 0.8f, Offset.Zero)
    drawCircle(Peach.al(a), 0.8f, Offset.Zero, style = Stroke(0.05f))
    for (i in 0 until 12) {
        val angle = (i * 30.0 * PI / 180.0).toFloat()
        val big = i % 3 == 0
        val inner = if (big) 0.56f else 0.63f
        drawLine(
            color = Peach.al(a),
            start = Offset(cos(angle) * inner, sin(angle) * inner),
            end = Offset(cos(angle) * 0.7f, sin(angle) * 0.7f),
            strokeWidth = if (big) 0.045f else 0.025f,
            cap = StrokeCap.Round,
        )
    }
    // Las agujas se miden desde las 12 en punto, en el sentido del reloj.
    fun hand(turns: Float, length: Float, width: Float, color: Color) {
        val angle = (turns * 2.0 * PI - PI / 2.0).toFloat()
        drawLine(color.al(a), Offset.Zero, Offset(cos(angle) * length, sin(angle) * length), strokeWidth = width, cap = StrokeCap.Round)
    }
    hand(0.9f + lt / 40f, 0.34f, 0.07f, Peach)
    hand(lt / 4f, 0.52f, 0.05f, Color(0xFFFFB27A))
    drawCircle(Color(0xFFFFB27A).al(a), 0.05f, Offset.Zero)
}

/** Nube lluviosa: la nube se mece y las gotas caen y se desvanecen. */
private fun DrawScope.cloudScene(lt: Float, a: Float) {
    fun cloud(color: Color, grow: Float) {
        drawCircle(color, 0.30f + grow, Offset(-0.38f, 0.0f))
        drawCircle(color, 0.40f + grow, Offset(0.0f, -0.18f))
        drawCircle(color, 0.30f + grow, Offset(0.38f, -0.02f))
        drawRoundRect(
            color,
            topLeft = Offset(-0.66f - grow, -0.02f - grow),
            size = Size(1.32f + 2 * grow, 0.34f + 2 * grow),
            cornerRadius = CornerRadius(0.17f + grow),
        )
    }
    for (i in 0 until 11) {
        val x = -0.55f + i * 0.11f
        val phase = (i * 0.37f) % 1f
        val progress = (lt * 0.9f + phase) % 1f
        val y = 0.36f + progress * 0.5f
        drawLine(
            color = Sky.al(a * (1f - progress)),
            start = Offset(x, y),
            end = Offset(x - 0.035f, y + 0.12f),
            strokeWidth = 0.04f,
            cap = StrokeCap.Round,
        )
    }
    translate(0f, sin(lt * 2f) * 0.025f) {
        cloud(Sky.al(a), 0.03f)
        cloud(SkySoft.al(a), 0f)
    }
}

/** Agenda: una página de calendario donde se marca un día y aparece un evento. */
private fun DrawScope.calendarScene(lt: Float, a: Float) {
    drawRoundRect(LilacSoft.al(a), Offset(-0.7f, -0.72f), Size(1.4f, 1.5f), CornerRadius(0.12f))
    drawRoundRect(Lilac.al(a), Offset(-0.7f, -0.72f), Size(1.4f, 0.3f), CornerRadius(0.12f))
    drawRoundRect(Lilac.al(a), Offset(-0.7f, -0.72f), Size(1.4f, 1.5f), CornerRadius(0.12f), style = Stroke(0.04f))
    for (side in listOf(-1f, 1f)) {
        drawLine(LilacDeep.al(a), Offset(side * 0.36f, -0.84f), Offset(side * 0.36f, -0.6f), strokeWidth = 0.07f, cap = StrokeCap.Round)
    }
    val x0 = -0.48f
    val y0 = -0.2f
    val step = 0.24f
    // Día marcado (columna 3, fila 1): un círculo que aparece con rebote y, después, una marca de verificación.
    val pop = smooth((lt - 0.8f) / 0.6f)
    val marked = Offset(x0 + 3 * step, y0 + step)
    drawCircle(Rose.al(a), 0.13f * pop, marked)
    // Evento (fila 2): una barra que se va alargando.
    val bar = smooth((lt - 1.8f) / 0.8f)
    drawRoundRect(
        Mint.al(a),
        topLeft = Offset(x0 - 0.1f, y0 + 2 * step - 0.07f),
        size = Size(0.2f + 0.5f * bar, 0.14f),
        cornerRadius = CornerRadius(0.07f),
    )
    for (row in 0 until 4) {
        for (col in 0 until 5) {
            drawCircle(Lilac.al(a), 0.045f, Offset(x0 + col * step, y0 + row * step))
        }
    }
    val check = smooth((lt - 2.8f) / 0.7f)
    if (check > 0f) {
        val p1 = Offset(marked.x - 0.06f, marked.y + 0.005f)
        val p2 = Offset(marked.x - 0.015f, marked.y + 0.05f)
        val p3 = Offset(marked.x + 0.07f, marked.y - 0.05f)
        val first = (check * 2f).coerceIn(0f, 1f)
        val second = (check * 2f - 1f).coerceIn(0f, 1f)
        drawLine(RoseDeep.al(a), p1, lerp(p1, p2, first), strokeWidth = 0.045f, cap = StrokeCap.Round)
        if (second > 0f) drawLine(RoseDeep.al(a), p2, lerp(p2, p3, second), strokeWidth = 0.045f, cap = StrokeCap.Round)
    }
}

private fun lerp(from: Offset, to: Offset, f: Float): Offset = Offset(from.x + (to.x - from.x) * f, from.y + (to.y - from.y) * f)

/** Preguntas: un globo que «piensa» y tres respuestas, una de las cuales se marca como elegida. */
private fun DrawScope.quizScene(lt: Float, a: Float) {
    val bubble = Path().apply {
        moveTo(-0.3f, -0.36f)
        lineTo(-0.46f, -0.18f)
        lineTo(-0.1f, -0.36f)
        close()
    }
    drawRoundRect(RoseSoft.al(a), Offset(-0.55f, -0.86f), Size(1.1f, 0.52f), CornerRadius(0.22f))
    drawRoundRect(Rose.al(a), Offset(-0.55f, -0.86f), Size(1.1f, 0.52f), CornerRadius(0.22f), style = Stroke(0.04f))
    drawPath(bubble, RoseSoft.al(a))
    for (i in -1..1) {
        drawCircle(RoseDeep.al(a), 0.05f + 0.02f * sin(lt * 5f + i), Offset(i * 0.22f, -0.6f))
    }
    val chosen = smooth((lt - 2.2f) / 0.5f)
    for (i in 0 until 3) {
        val top = -0.02f + i * 0.34f
        val picked = i == 1
        val fill = if (picked) lerpColor(SkySoft, Mint, chosen) else SkySoft
        val line = if (picked) lerpColor(Sky, Color(0xFF8FD8B0), chosen) else Sky
        drawRoundRect(fill.al(a), Offset(-0.65f, top), Size(1.3f, 0.26f), CornerRadius(0.13f))
        drawRoundRect(line.al(a), Offset(-0.65f, top), Size(1.3f, 0.26f), CornerRadius(0.13f), style = Stroke(0.03f))
        val radio = Offset(-0.5f, top + 0.13f)
        drawCircle(line.al(a), 0.06f, radio, style = Stroke(0.03f))
        if (picked && chosen > 0f) drawCircle(Color(0xFF8FD8B0).al(a * chosen), 0.035f * chosen, radio)
        drawLine(line.al(a), Offset(-0.34f, top + 0.13f), Offset(-0.34f + 0.5f + 0.1f * (i % 2), top + 0.13f), strokeWidth = 0.04f, cap = StrokeCap.Round)
    }
}

private fun lerpColor(from: Color, to: Color, f: Float): Color = Color(
    red = from.red + (to.red - from.red) * f,
    green = from.green + (to.green - from.green) * f,
    blue = from.blue + (to.blue - from.blue) * f,
    alpha = 1f,
)

/** Cumpleaños: un regalo cuya tapa salta y confeti que cae. */
private fun DrawScope.giftScene(lt: Float, a: Float) {
    val confetti = listOf(Mint, Butter, Sky, Lilac, Peach)
    for (i in 0 until 14) {
        val x = -0.8f + ((i * 0.137f) % 1f) * 1.6f
        val progress = (lt * 0.45f + (i * 0.173f) % 1f) % 1f
        val y = -0.95f + progress * 1.9f
        val side = 0.07f + 0.03f * (i % 3)
        rotate(degrees = lt * 90f + i * 40f, pivot = Offset(x, y)) {
            drawRect(
                confetti[i % confetti.size].al(a * (1f - progress * 0.6f)),
                topLeft = Offset(x - side / 2f, y - side / 2f),
                size = Size(side, side * 0.6f),
            )
        }
    }
    val hop = abs(sin(lt * 3f)) * 0.1f
    drawRoundRect(Rose.al(a), Offset(-0.5f, 0.1f), Size(1.0f, 0.62f), CornerRadius(0.06f))
    drawRect(Butter.al(a), Offset(-0.09f, 0.1f), Size(0.18f, 0.62f))
    drawRoundRect(RoseDeep.al(a), Offset(-0.58f, -0.14f - hop), Size(1.16f, 0.26f), CornerRadius(0.06f))
    drawRect(Butter.al(a), Offset(-0.09f, -0.14f - hop), Size(0.18f, 0.26f))
    for (side in listOf(-1f, 1f)) {
        drawCircle(ButterDeep.al(a), 0.12f, Offset(side * 0.14f, -0.26f - hop), style = Stroke(0.05f))
    }
}

/** Amanecer: el sol sube sobre las colinas y sus rayos giran despacio. */
private fun DrawScope.sunriseScene(lt: Float, a: Float) {
    val horizon = 0.4f
    val rise = smooth(lt / 3.5f)
    val sun = Offset(0f, horizon + 0.45f - rise * 0.8f)
    clipRect(left = -1f, top = -1f, right = 1f, bottom = horizon) {
        for (i in 0 until 12) {
            val angle = (i * 30.0 + lt * 8.0) * PI / 180.0
            val cs = cos(angle).toFloat()
            val sn = sin(angle).toFloat()
            drawLine(
                color = ButterDeep.al(a * rise),
                start = Offset(sun.x + cs * 0.52f, sun.y + sn * 0.52f),
                end = Offset(sun.x + cs * 0.72f, sun.y + sn * 0.72f),
                strokeWidth = 0.05f,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(Butter.al(a), 0.38f, sun)
        drawCircle(ButterDeep.al(a), 0.38f, sun, style = Stroke(0.04f))
    }
    clipRect(left = -1f, top = -1f, right = 1f, bottom = 0.9f) {
        drawCircle(MintSoft.al(a), 0.95f, Offset(-0.55f, horizon + 0.95f))
        drawCircle(Mint.al(a), 0.85f, Offset(0.6f, horizon + 0.9f))
    }
}
