package com.wakeagenda.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Colores del fondo de una escena meteorológica; [dark] indica si el texto encima debe ser claro. */
data class SceneColors(val top: Color, val bottom: Color, val dark: Boolean)

fun sceneColors(kind: SkyKind, night: Boolean): SceneColors = if (night) {
    when (kind) {
        SkyKind.CLEAR, SkyKind.PARTLY -> SceneColors(Color(0xFF141C3D), Color(0xFF2B3A6B), true)
        SkyKind.CLOUDY -> SceneColors(Color(0xFF1F2538), Color(0xFF343C55), true)
        SkyKind.FOG -> SceneColors(Color(0xFF2A3040), Color(0xFF3E4559), true)
        SkyKind.RAIN -> SceneColors(Color(0xFF1A2236), Color(0xFF2C3A56), true)
        SkyKind.SNOW -> SceneColors(Color(0xFF2A3350), Color(0xFF46547A), true)
        SkyKind.STORM -> SceneColors(Color(0xFF10131F), Color(0xFF26233F), true)
    }
} else {
    when (kind) {
        SkyKind.CLEAR -> SceneColors(Color(0xFFBFE3FF), Color(0xFFFFF1C9), false)
        SkyKind.PARTLY -> SceneColors(Color(0xFFC9E4FA), Color(0xFFF3EEDB), false)
        SkyKind.CLOUDY -> SceneColors(Color(0xFFCDD4DF), Color(0xFFEDEFF3), false)
        SkyKind.FOG -> SceneColors(Color(0xFFD9DEE3), Color(0xFFEFF1F3), false)
        SkyKind.RAIN -> SceneColors(Color(0xFF9FB3CC), Color(0xFFCBD7E6), false)
        SkyKind.SNOW -> SceneColors(Color(0xFFDDE9F7), Color(0xFFF7FBFF), false)
        SkyKind.STORM -> SceneColors(Color(0xFF3F4863), Color(0xFF6A7494), true)
    }
}

private const val TAU = (2 * PI).toFloat()
private fun frac(v: Float): Float = v - floor(v)

private val stars = List(26) { i -> Triple(frac(i * 0.6180339f), frac(i * 0.3819660f + 0.1f) * 0.85f, 0.5f + frac(i * 0.37f)) }

/**
 * Fondo animado de la ficha de tiempo del evento: sol que entra por la esquina, noche con luna y estrellas,
 * nubes a la deriva, lluvia que salpica el suelo, nieve que se acumula, niebla, tormenta y hojas con viento
 * en otoño. Se dibuja todo en un Canvas y solo lee las fases del reloj dentro del dibujo.
 */
@Composable
fun WeatherScene(kind: SkyKind, night: Boolean, autumn: Boolean, modifier: Modifier = Modifier) {
    val clock = rememberSkyClock()
    val colors = sceneColors(kind, night)
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(colors.top, colors.bottom)))
        when (kind) {
            SkyKind.CLEAR -> { celestial(clock, night); if (autumn) drawWindLeaves(clock) }
            SkyKind.PARTLY -> { celestial(clock, night); drawDriftingClouds(2, clock, cloudColor(night, 0.85f)); if (autumn) drawWindLeaves(clock) }
            SkyKind.CLOUDY -> { drawDriftingClouds(4, clock, cloudColor(night, 0.9f)); if (autumn) drawWindLeaves(clock) }
            SkyKind.FOG -> drawFog(clock, Color.White.copy(alpha = if (night) 0.14f else 0.55f))
            SkyKind.RAIN -> {
                drawDriftingClouds(3, clock, if (night) Color(0xFF4A5675).copy(alpha = 0.8f) else Color(0xFF7F90AA).copy(alpha = 0.85f))
                rain(clock, heavy = false, night = night)
                splashes(clock, night)
            }
            SkyKind.SNOW -> {
                drawDriftingClouds(2, clock, cloudColor(night, 0.7f))
                snow(clock, night)
            }
            SkyKind.STORM -> {
                drawDriftingClouds(4, clock, Color(0xFF2B3047).copy(alpha = 0.9f))
                rain(clock, heavy = true, night = true)
                splashes(clock, true)
                drawLightning(clock)
            }
        }
    }
}

private fun cloudColor(night: Boolean, alpha: Float) =
    if (night) Color(0xFF6B7699).copy(alpha = 0.45f * alpha) else Color.White.copy(alpha = alpha)

/** Sol (día) o luna y estrellas (noche). El sol asoma en la esquina superior izquierda y sus rayos barren la tarjeta. */
private fun DrawScope.celestial(clock: SkyClock, night: Boolean) {
    if (night) {
        drawTwinkleStars(stars, clock, strength = 1f)
        val r = size.height * 0.16f
        val c = Offset(size.width * 0.86f, size.height * 0.26f)
        drawCircle(Brush.radialGradient(listOf(Color(0x33FFF3C4), Color.Transparent), c, r * 3f), r * 3f, c)
        drawCircle(Color(0xFFFFF3C4), r, c)
        drawCircle(Color(0xFF1C2650), r * 0.85f, c + Offset(r * 0.5f, -r * 0.2f))
        return
    }
    val corner = Offset.Zero
    val reach = hypot(size.width, size.height)
    val pulse = 0.5f + 0.5f * sin(TAU * clock.twinkle.value)
    // Halo
    val halo = size.height * (1.3f + 0.1f * pulse)
    drawCircle(Brush.radialGradient(listOf(Color(0xCCFFE08A), Color.Transparent), corner, halo), halo, corner)
    // Rayos de luz que entran en abanico
    val count = 7
    for (i in 0 until count) {
        val base = (8f + i * 12f) * PI.toFloat() / 180f
        val sway = sin(TAU * (clock.rotate.value * 6f + i * 0.17f)) * 0.035f
        val half = 0.045f + 0.02f * sin(TAU * (clock.twinkle.value + i * 0.3f))
        val a1 = base + sway - half
        val a2 = base + sway + half
        val p = Path().apply {
            moveTo(0f, 0f)
            lineTo(cos(a1) * reach, sin(a1) * reach)
            lineTo(cos(a2) * reach, sin(a2) * reach)
            close()
        }
        drawPath(p, Brush.radialGradient(listOf(Color(0x55FFF4C2), Color.Transparent), corner, reach * 0.8f))
    }
    drawCircle(Color(0xFFFFC53D), size.height * (0.2f + 0.01f * pulse), corner)
}

private fun DrawScope.rain(clock: SkyClock, heavy: Boolean, night: Boolean) {
    val drops = if (heavy) 46 else 34
    val length = size.height * 0.08f
    val color = if (night || heavy) Color(0xFFBFD8FF).copy(alpha = 0.6f) else Color(0xFF3F6FB0).copy(alpha = 0.6f)
    for (i in 0 until drops) {
        val x0 = frac(i * 0.6180339f)
        val y = frac(clock.fall.value * (0.9f + 0.4f * frac(i * 0.37f)) + i * 0.137f)
        val px = size.width * x0 + y * size.height * 0.12f
        val py = y * size.height * 0.94f
        drawLine(color, Offset(px, py), Offset(px - length * 0.25f, py + length), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** Círculos que se expanden y se desvanecen en el suelo, como las gotas al caer. */
private fun DrawScope.splashes(clock: SkyClock, night: Boolean) {
    val color = if (night) Color(0xFFBFD8FF) else Color(0xFF3F6FB0)
    val ground = size.height - 7.dp.toPx()
    for (i in 0 until 10) {
        val ph = frac(clock.fall.value * 1f + i * 0.113f)
        val x = size.width * frac(i * 0.7548776f + 0.05f)
        val y = ground - (i % 3) * 5.dp.toPx()
        val rx = ph * 16.dp.toPx()
        val ry = rx * 0.35f
        drawOval(color.copy(alpha = (1f - ph) * 0.7f), Offset(x - rx, y - ry), Size(rx * 2f, ry * 2f), style = Stroke(1.5.dp.toPx()))
    }
}

private fun DrawScope.snow(clock: SkyClock, night: Boolean) {
    val flake = if (night) Color.White.copy(alpha = 0.9f) else Color(0xFF9DB7D6)
    for (i in 0 until 34) {
        val y = frac(clock.rotate.value * 12f * (0.8f + 0.4f * frac(i * 0.29f)) + i * 0.071f)
        val sway = sin(TAU * (clock.rotate.value * 20f + i * 0.13f)) * size.width * 0.02f
        val x = size.width * frac(i * 0.6180339f) + sway
        drawCircle(flake, radius = (1.5f + 2.5f * frac(i * 0.53f)).dp.toPx(), center = Offset(x, y * size.height))
    }
    // Nieve acumulada en el suelo.
    val pile = 8.dp.toPx()
    drawRoundRect(Color.White.copy(alpha = if (night) 0.85f else 0.95f), Offset(0f, size.height - pile), Size(size.width, pile), androidx.compose.ui.geometry.CornerRadius(pile))
}
