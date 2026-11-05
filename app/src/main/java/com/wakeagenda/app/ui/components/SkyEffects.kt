package com.wakeagenda.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Tipo de cielo que se dibuja, derivado del código WMO de Open-Meteo. */
enum class SkyKind { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, STORM }

/** Viento a partir del cual caen hojas en la cabecera (km/h). */
const val WINDY_KMH = 25.0

fun skyKindFor(code: Int?): SkyKind = when (code) {
    null, 0 -> SkyKind.CLEAR
    1, 2 -> SkyKind.PARTLY
    3 -> SkyKind.CLOUDY
    45, 48 -> SkyKind.FOG
    in 51..67, in 80..82 -> SkyKind.RAIN
    in 71..77, 85, 86 -> SkyKind.SNOW
    95, 96, 99 -> SkyKind.STORM
    else -> SkyKind.CLOUDY
}

/** Fases 0..1 de las animaciones de fondo; se leen dentro del dibujo, así no recomponen la pantalla. */
class SkyClock(
    val drift: State<Float>,
    val twinkle: State<Float>,
    val fall: State<Float>,
    val rotate: State<Float>,
)

/**
 * Reloj de las animaciones del cielo. Con [animate] = false (vistas previas) o si el móvil tiene las animaciones
 * desactivadas (Accesibilidad › Quitar animaciones), se queda quieto en un instante agradable.
 */
@Composable
fun rememberSkyClock(animate: Boolean = true): SkyClock {
    val context = LocalContext.current
    val systemOff = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    if (!animate || systemOff) {
        return remember {
            SkyClock(mutableFloatStateOf(0.35f), mutableFloatStateOf(0.5f), mutableFloatStateOf(0.4f), mutableFloatStateOf(0.1f))
        }
    }
    val t = rememberInfiniteTransition(label = "sky")
    @Composable fun phase(millis: Int, label: String) = t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
        label = label,
    )
    return SkyClock(
        drift = phase(90_000, "drift"),
        twinkle = phase(4_000, "twinkle"),
        fall = phase(1_100, "fall"),
        rotate = phase(40_000, "rotate"),
    )
}

private const val TAU = (2 * PI).toFloat()
private fun frac(v: Float): Float = v - floor(v)

/** Estrellas que parpadean con ritmos distintos. */
internal fun DrawScope.drawTwinkleStars(stars: List<Triple<Float, Float, Float>>, clock: SkyClock, strength: Float) {
    val phase = clock.twinkle.value
    stars.forEachIndexed { i, (x, y, s) ->
        val pulse = 0.5f + 0.5f * sin(TAU * (phase + i * 0.173f))
        val alpha = (0.25f + 0.75f * pulse) * strength
        val radius = size.height * 0.008f * s * (0.8f + 0.4f * pulse) + 1.5f
        drawCircle(Color.White.copy(alpha = alpha), radius = radius, center = Offset(size.width * x, size.height * y))
    }
}

/** Rayos del sol: giran despacio y vibran (se alargan y acortan) a distinto ritmo. */
internal fun DrawScope.drawSunRays(center: Offset, sunRadius: Float, color: Color, clock: SkyClock, strength: Float) {
    val count = 14
    val spin = clock.rotate.value * TAU
    val beat = clock.twinkle.value
    for (i in 0 until count) {
        val angle = spin * 0.6f + i * TAU / count
        val wobble = 0.5f + 0.5f * sin(TAU * (beat * 2f + i * 0.21f))
        val inner = sunRadius * 1.35f
        val outer = inner + sunRadius * (0.35f + 0.4f * wobble)
        drawLine(
            color = color.copy(alpha = 0.85f * strength),
            start = Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
            end = Offset(center.x + cos(angle) * outer, center.y + sin(angle) * outer),
            strokeWidth = size.height * 0.011f,
            cap = StrokeCap.Round,
        )
    }
}

/** Nubes a la deriva de izquierda a derecha, cada una a su altura y velocidad. */
internal fun DrawScope.drawDriftingClouds(count: Int, clock: SkyClock, color: Color) {
    val w = size.width
    val h = size.height
    for (i in 0 until count) {
        val speed = 1f + (i % 3) * 0.6f
        val travel = frac(clock.drift.value * speed + i.toFloat() / count)
        val unit = h * (0.085f + 0.025f * (i % 2))
        val x = travel * (w + unit * 7f) - unit * 5f
        val y = h * (0.12f + 0.12f * (i % 3))
        drawCircle(color, unit, Offset(x, y))
        drawCircle(color, unit * 1.25f, Offset(x + unit * 1.2f, y - unit * 0.35f))
        drawCircle(color, unit * 0.95f, Offset(x + unit * 2.4f, y))
        drawRoundRect(color, Offset(x - unit * 0.6f, y), Size(unit * 4.2f, unit), CornerRadius(unit * 0.5f))
    }
}

/** Bandas de niebla que se desplazan lentamente. */
internal fun DrawScope.drawFog(clock: SkyClock, color: Color) {
    for (i in 0 until 3) {
        val sway = sin(TAU * (clock.rotate.value * 4f + i * 0.33f)) * size.width * 0.06f
        drawRoundRect(
            color = color,
            topLeft = Offset(-size.width * 0.1f + sway, size.height * (0.3f + 0.17f * i)),
            size = Size(size.width * 1.2f, size.height * 0.1f),
            cornerRadius = CornerRadius(size.height * 0.05f),
        )
    }
}

/** Gotas inclinadas que caen en bucle. */
internal fun DrawScope.drawRain(clock: SkyClock, heavy: Boolean) {
    val drops = if (heavy) 46 else 34
    val length = size.height * 0.055f
    for (i in 0 until drops) {
        val x0 = frac(i * 0.6180339f)
        val y = frac(clock.fall.value * (0.9f + 0.4f * frac(i * 0.37f)) + i * 0.137f)
        val px = size.width * x0 + y * size.height * 0.12f
        val py = y * size.height
        drawLine(
            color = Color(0xFFBFD8FF).copy(alpha = 0.55f),
            start = Offset(px, py),
            end = Offset(px - length * 0.25f, py + length),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Copos que caen despacio balanceándose. */
internal fun DrawScope.drawSnow(clock: SkyClock) {
    for (i in 0 until 30) {
        val y = frac(clock.rotate.value * 12f * (0.8f + 0.4f * frac(i * 0.29f)) + i * 0.071f)
        val sway = sin(TAU * (clock.rotate.value * 20f + i * 0.13f)) * size.width * 0.02f
        val x = size.width * frac(i * 0.6180339f) + sway
        drawCircle(
            Color.White.copy(alpha = 0.85f),
            radius = (1.5f + 2.5f * frac(i * 0.53f)).dp.toPx(),
            center = Offset(x, y * size.height),
        )
    }
}

/** Destello breve y periódico de los rayos. */
internal fun DrawScope.drawLightning(clock: SkyClock) {
    val k = frac(clock.rotate.value * 8f)
    if (k < 0.05f) {
        drawRect(Color.White.copy(alpha = 0.45f * (1f - k / 0.05f)))
    }
}

private val leafColors = listOf(Color(0xFFE08A2E), Color(0xFF7DB84A), Color(0xFFC9572B), Color(0xFFB8A12E))

/** Hojas llevadas por el viento de un lado a otro. */
internal fun DrawScope.drawWindLeaves(clock: SkyClock) {
    for (i in 0 until 7) {
        val x = frac(clock.rotate.value * 3f + i * 0.19f) * size.width * 1.2f - size.width * 0.1f
        val bob = sin(TAU * (clock.rotate.value * 12f + i * 0.3f))
        val y = size.height * (0.38f + 0.4f * frac(i * 0.37f)) + bob * size.height * 0.05f
        val w = size.height * 0.035f
        rotate(degrees = bob * 40f + i * 25f, pivot = Offset(x, y)) {
            drawOval(leafColors[i % leafColors.size].copy(alpha = 0.9f), Offset(x - w, y - w * 0.5f), Size(w * 2f, w))
        }
    }
}
