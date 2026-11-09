package com.wakeagenda.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.scenery.SceneSpec
import com.wakeagenda.app.scenery.Scenery
import com.wakeagenda.app.scenery.Terrain
import com.wakeagenda.app.ui.theme.LocalDarkTheme
import com.wakeagenda.app.ui.theme.LocalThemeMode
import com.wakeagenda.app.ui.theme.ThemeMode
import com.wakeagenda.app.ui.util.DayPeriod
import com.wakeagenda.app.ui.util.dayPeriodFor
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

internal class HeaderPalette(
    val sky: List<Color>,
    val sunColor: Color,
    val sunGlow: Color,
    val sunAt: Offset,
    val backRange: Color,
    val frontRange: Color,
    val isNight: Boolean = false,
)

internal fun paletteFor(period: DayPeriod, hour: Int, dark: Boolean): HeaderPalette = if (dark) darkPaletteFor(period, hour) else lightPaletteFor(period, hour)

private fun darkPaletteFor(period: DayPeriod, hour: Int): HeaderPalette = when (period) {
    DayPeriod.MORNING -> HeaderPalette(
        // Amanecer sobre montañas oscuras
        sky = listOf(Color(0xFF14204A), Color(0xFF5A3A5E), Color(0xFFE0773A)),
        sunColor = Color(0xFFFFB347), sunGlow = Color(0xFFFF8A3D),
        sunAt = Offset(0.78f, 0.6f),
        backRange = Color(0xFF2A2A50), frontRange = Color(0xFF14152E),
    )
    DayPeriod.AFTERNOON -> HeaderPalette(
        // Atardecer intenso
        sky = listOf(Color(0xFF16224F), Color(0xFF6B3F66), Color(0xFFFF8A3D)),
        sunColor = Color(0xFFFFB347), sunGlow = Color(0xFFFF7A1A),
        sunAt = Offset(0.74f, 0.62f),
        backRange = Color(0xFF2B2B52), frontRange = Color(0xFF12132B),
    )
    DayPeriod.NIGHT -> HeaderPalette(
        sky = listOf(Color(0xFF070B1A), Color(0xFF111A3A), Color(0xFF1D2A55)),
        sunColor = Color(0xFFFFF4D6), sunGlow = Color(0xFF9FB4FF),
        sunAt = Offset(0.78f, 0.36f),
        backRange = Color(0xFF1B2447), frontRange = Color(0xFF0F1530),
        isNight = true,
    )
}

private fun lightPaletteFor(period: DayPeriod, hour: Int): HeaderPalette = when (period) {
    DayPeriod.MORNING -> HeaderPalette(
        sky = listOf(Color(0xFFBFDDFF), Color(0xFFFFE3C8), Color(0xFFFFF3E6)),
        sunColor = Color(0xFFFFD36B), sunGlow = Color(0xFFFFE08A),
        sunAt = Offset(0.78f, 0.55f),
        backRange = Color(0xFFB4D2F2), frontRange = Color(0xFF93BDE8),
    )
    DayPeriod.AFTERNOON ->
        if (hour >= 19) HeaderPalette(
            // Atardecer: sol bajo y cielo cálido
            sky = listOf(Color(0xFFB7C8F5), Color(0xFFFFC9A3), Color(0xFFFFE8D6)),
            sunColor = Color(0xFFFF9A5B), sunGlow = Color(0xFFFFB27A),
            sunAt = Offset(0.74f, 0.66f),
            backRange = Color(0xFFC3BCE6), frontRange = Color(0xFF9F9ACF),
        ) else HeaderPalette(
            // Tarde: cielo azul claro y sol alto
            sky = listOf(Color(0xFF9CCBFF), Color(0xFFD3E9FF), Color(0xFFF4FAFF)),
            sunColor = Color(0xFFFFC94D), sunGlow = Color(0xFFFFE9A0),
            sunAt = Offset(0.74f, 0.32f),
            backRange = Color(0xFFA9CCEB), frontRange = Color(0xFF86B3DD),
        )
    DayPeriod.NIGHT -> HeaderPalette(
        sky = listOf(Color(0xFFA9B5E8), Color(0xFFD0D6F4), Color(0xFFEEF0FB)),
        sunColor = Color(0xFFFFF4D6), sunGlow = Color(0xFFFFFFFF),
        sunAt = Offset(0.78f, 0.36f),
        backRange = Color(0xFF99A5D8), frontRange = Color(0xFF7886C2),
        isNight = true,
    )
}

/** Posiciones relativas (x, y, tamaño) de las estrellas de la noche. */
private val stars = listOf(
    Triple(0.08f, 0.14f, 1.0f), Triple(0.20f, 0.30f, 0.7f), Triple(0.31f, 0.10f, 0.9f),
    Triple(0.42f, 0.24f, 0.6f), Triple(0.55f, 0.12f, 1.1f), Triple(0.64f, 0.30f, 0.7f),
    Triple(0.90f, 0.14f, 0.8f), Triple(0.95f, 0.46f, 0.6f), Triple(0.14f, 0.50f, 0.6f),
    Triple(0.48f, 0.42f, 0.5f),
)


/** Paisaje que se dibuja (lo da AppNav a partir de SceneryRepository). */
val LocalScenery = compositionLocalOf { SceneSpec.DEFAULT }

/** Cielo de ahora en «Mi ciudad» y si hace viento (lo da AppNav a partir de SkyNow). */
val LocalSkyNow = compositionLocalOf { SkyKind.CLEAR to false }

/** Matiza la paleta con los colores del tema (Océano, Bosque, Atardecer, Arena, Medianoche, Dorado). */
private fun HeaderPalette.themed(theme: ThemeMode): HeaderPalette {
    fun tinted(skyTint: List<Color>, skyAmount: Float, land: Color, landAmount: Float, glow: Color? = null) = HeaderPalette(
        sky = sky.mapIndexed { i, c -> lerp(c, skyTint[i.coerceAtMost(skyTint.lastIndex)], skyAmount) },
        sunColor = sunColor,
        sunGlow = glow ?: sunGlow,
        sunAt = sunAt,
        backRange = lerp(backRange, land, landAmount * 0.8f),
        frontRange = lerp(frontRange, land, landAmount),
        isNight = isNight,
    )
    return when (theme) {
        ThemeMode.OCEAN -> tinted(listOf(Color(0xFF9FE3F2)), 0.20f, Color(0xFF3F93AE), 0.40f)
        ThemeMode.FOREST -> tinted(listOf(Color(0xFFCDEFD6)), 0.18f, Color(0xFF4A9466), 0.50f)
        ThemeMode.SUNSET -> tinted(listOf(Color(0xFFFFC2D4)), 0.25f, Color(0xFFB27497), 0.45f)
        // Arena: cielo de papel tostado (mezclar azul y arena a medias daría un gris sucio, así que pesa más la arena).
        ThemeMode.SAND -> tinted(
            listOf(Color(0xFFE2BE8E), Color(0xFFF3DBB8), Color(0xFFFAEEDC)), 0.80f,
            Color(0xFFB4865A), 0.80f, glow = Color(0xFFFFD39A),
        )
        ThemeMode.MIDNIGHT -> tinted(listOf(Color(0xFF000000)), 0.40f, Color(0xFF16112B), 0.55f, glow = Color(0xFFB9A2FF))
        ThemeMode.GOLD -> tinted(listOf(Color(0xFF3A2A10)), 0.30f, Color(0xFF2B2014), 0.60f, glow = Color(0xFFE5B85C))
        else -> this
    }
}

/**
 * Ilustración de cabecera que cambia con la franja (mañana, tarde o noche), el tiempo, el tema y el paisaje de
 * «Mi ciudad»: gran ciudad, ciudad, pueblo, montaña, campo o costa, con montañas, lomas o el mar al fondo.
 *
 * [band]: versión para la franja de las demás pestañas, sin lluvia, nieve ni hojas sobre el contenido.
 * [animate]: false en las vistas previas de Ajustes (quieta).
 */
@Composable
fun SunriseHeader(
    modifier: Modifier = Modifier,
    period: DayPeriod = DayPeriod.MORNING,
    hour: Int = 9,
    sky: SkyKind = SkyKind.CLEAR,
    windy: Boolean = false,
    scene: SceneSpec = LocalScenery.current,
    band: Boolean = false,
    animate: Boolean = true,
) {
    val fade = MaterialTheme.colorScheme.background
    val dark = LocalDarkTheme.current
    val theme = LocalThemeMode.current
    val palette = remember(period, hour, dark, theme) { paletteFor(period, hour, dark).themed(theme) }
    val clock = rememberSkyClock(animate)
    Spacer(
        modifier.drawWithCache {
            val layout = SceneLayout.build(scene, size.width, size.height)
            val colors = LandscapeColors(palette, dark)
            onDrawBehind { drawHeaderScene(layout, colors, palette, dark, clock, sky, windy, hour, band, fade) }
        },
    )
}

/** Dibuja la escena completa de la cabecera (cielo, sol o luna, nubes, paisaje y tiempo); la usan Inicio y el widget. */
private fun DrawScope.drawHeaderScene(
    layout: SceneLayout,
    colors: LandscapeColors,
    palette: HeaderPalette,
    dark: Boolean,
    clock: SkyClock,
    sky: SkyKind,
    windy: Boolean,
    hour: Int,
    band: Boolean,
    fade: Color,
) {
    // Con cielo cubierto el sol/luna se apagan y las estrellas desaparecen.
    val covered = sky != SkyKind.CLEAR && sky != SkyKind.PARTLY
    val sunVisibility = if (covered) 0.3f else if (sky == SkyKind.PARTLY) 0.8f else 1f
    val cloudColor = when {
        sky == SkyKind.RAIN || sky == SkyKind.STORM -> Color(0xFF6B7690).copy(alpha = 0.85f)
        palette.isNight || dark -> Color(0xFF9AA6CC).copy(alpha = 0.45f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val cloudCount = when (sky) {
        SkyKind.CLEAR -> 1
        SkyKind.PARTLY -> 2
        SkyKind.CLOUDY, SkyKind.RAIN, SkyKind.SNOW -> 4
        SkyKind.STORM -> 5
        SkyKind.FOG -> 0
    }
    // Ventanas encendidas al anochecer, de noche y al amanecer.
    val lit = palette.isNight || hour >= 19 || hour < 8
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(palette.sky))

    if (palette.isNight && !covered) {
        drawTwinkleStars(stars, clock, strength = if (sky == SkyKind.PARTLY) 0.6f else 1f)
    }

    val sun = Offset(w * palette.sunAt.x, h * palette.sunAt.y)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(palette.sunGlow.copy(alpha = (if (palette.isNight) 0.55f else 0.8f) * sunVisibility), palette.sunGlow.copy(alpha = 0f)),
            center = sun, radius = h * 0.75f,
        ),
        radius = h * 0.75f,
        center = sun,
    )
    if (palette.isNight) {
        // Media luna: círculo menos otro desplazado (sin tapar el cielo con un color plano)
        val r = h * 0.085f
        val moon = Path().apply { addOval(Rect(sun, r)) }
        val cut = Path().apply { addOval(Rect(Offset(sun.x + r * 0.55f, sun.y - r * 0.2f), r * 0.9f)) }
        drawPath(Path.combine(PathOperation.Difference, moon, cut), palette.sunColor.copy(alpha = sunVisibility))
    } else {
        drawCircle(palette.sunColor.copy(alpha = sunVisibility), radius = h * 0.085f, center = sun)
        if (!covered) drawSunRays(sun, h * 0.085f, palette.sunColor, clock, sunVisibility)
    }
    if (cloudCount > 0) drawDriftingClouds(cloudCount, clock, cloudColor)
    if (sky == SkyKind.FOG) drawFog(clock, Color.White.copy(alpha = if (dark) 0.14f else 0.45f))

    drawScene(layout, colors, clock, lit, sun)

    if (!band) {
        when (sky) {
            SkyKind.RAIN -> drawRain(clock, heavy = false)
            SkyKind.STORM -> { drawRain(clock, heavy = true); drawLightning(clock) }
            SkyKind.SNOW -> drawSnow(clock)
            else -> Unit
        }
        if (windy) drawWindLeaves(clock)
    }

    drawRect(Brush.verticalGradient(colors = listOf(Color.Transparent, fade), startY = h * 0.55f, endY = h))
}

/**
 * Fondo del widget «Mi día»: el mismo paisaje de Inicio (ciudad, pueblo, costa…) con el cielo de la hora y del tiempo
 * de hoy, quieto (un widget no puede animar un dibujo), y un velo del color del widget para que el texto se lea.
 */
fun renderWidgetBackground(
    scene: SceneSpec,
    sky: SkyKind,
    hour: Int,
    dark: Boolean,
    theme: ThemeMode,
    surface: Color,
    width: Int,
    height: Int,
): ImageBitmap {
    val image = ImageBitmap(width, height)
    val palette = paletteFor(dayPeriodFor(hour), hour, dark).themed(theme)
    val still = SkyClock(mutableFloatStateOf(0.35f), mutableFloatStateOf(0.5f), mutableFloatStateOf(0.4f), mutableFloatStateOf(0.1f))
    val area = Size(width.toFloat(), height.toFloat())
    // 900 px de ancho son unos 355 dp en un móvil: densidad 2,5 para que trazos y gotas tengan su grosor.
    CanvasDrawScope().draw(Density(2.5f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), area) {
        drawHeaderScene(SceneLayout.build(scene, area.width, area.height), LandscapeColors(palette, dark), palette, dark, still, sky, false, hour, band = false, fade = surface)
        drawRect(surface.copy(alpha = WIDGET_VEIL))
    }
    return image
}

/** Cuánto se tapa el paisaje del widget con el color de fondo (más = texto más legible, paisaje más tenue). */
private const val WIDGET_VEIL = 0.34f

/**
 * Franja del paisaje detrás de la cabecera de Alarmas, Agenda, Ocio, Trivial y Ajustes: la misma escena que Inicio,
 * más tenue y sin lluvia ni nieve sobre el contenido. Aparece y desaparece con suavidad al cambiar de pestaña.
 */
@Composable
fun SceneryBand(visible: Boolean, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(450), label = "sceneryBand")
    if (alpha <= 0.01f) return
    val (sky, _) = LocalSkyNow.current
    val hour by produceState(LocalTime.now().hour) {
        while (true) {
            delay(60_000)
            value = LocalTime.now().hour
        }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    SunriseHeader(
        modifier
            .fillMaxWidth()
            .height(top + 150.dp)
            .graphicsLayer { this.alpha = alpha * 0.6f },
        period = dayPeriodFor(hour),
        hour = hour,
        sky = sky,
        band = true,
    )
}

/** Vista previa quieta de un paisaje (selector de Ajustes). */
@Composable
fun SceneryPreview(scene: SceneSpec, modifier: Modifier = Modifier) {
    val hour = remember { LocalTime.now().hour }
    SunriseHeader(modifier, period = dayPeriodFor(hour), hour = hour, scene = scene, animate = false)
}

// ───────────────────────────── Dibujo de las escenas ─────────────────────────────

private class LandscapeColors(palette: HeaderPalette, dark: Boolean) {
    val back = palette.backRange
    val front = palette.frontRange
    val far = lerp(palette.backRange, palette.frontRange, 0.45f)
    val detail = lerp(palette.frontRange, Color.Black, if (dark) 0.18f else 0.10f)
    val sea = lerp(palette.backRange, if (dark) Color(0xFF1F3C6B) else Color(0xFF4F97D6), 0.45f)
    val glint = if (palette.isNight) palette.sunColor.copy(alpha = 0.30f) else Color.White.copy(alpha = if (dark) 0.18f else 0.38f)
    val window = Color(0xFFFFD58A)
    val windowAlpha = if (dark) 0.85f else 0.7f
}

/** Formas de una escena para un tamaño concreto (se calculan una vez; luego solo se dibujan). */
private class SceneLayout(
    val back: Path?,
    val seaHorizon: Float?,
    val front: Path?,
    val far: Path?,
    val near: Path?,
    val details: Path?,
    val windows: FloatArray,
    val farWindows: FloatArray,
    val lantern: Offset?,
    /** Tramo horizontal (fracciones del ancho) por el que navega el velero; null sin velero. */
    val boatRange: ClosedFloatingPointRange<Float>?,
) {
    companion object {
        fun build(scene: SceneSpec, w: Float, h: Float): SceneLayout {
            val b = Builder(w, h)
            val sea = scene.terrain == Terrain.COAST
            val urbanUntil = if (sea && scene.scenery.isUrban) 0.70f else 1f
            when (scene.terrain) {
                Terrain.MOUNTAIN -> b.back = mountainsBack(w, h)
                Terrain.FLAT -> b.back = hills(w, h, base = 0.71f, amp = 0.03f, phase = 0.3f)
                Terrain.COAST -> b.back = headland(w, h)
            }
            when (scene.scenery) {
                Scenery.MOUNTAIN -> b.front = mountainsFront(w, h)
                Scenery.COUNTRYSIDE -> b.countryside()
                Scenery.COAST -> b.coast()
                Scenery.TOWN -> b.town(urbanUntil)
                Scenery.CITY -> b.city(urbanUntil)
                Scenery.METROPOLIS -> b.metropolis(urbanUntil)
            }
            val boat = when {
                scene.scenery == Scenery.COAST -> 0.06f..0.48f
                sea && scene.scenery.isUrban -> 0.76f..0.94f
                else -> null
            }
            return SceneLayout(
                back = b.back,
                seaHorizon = if (sea) h * HORIZON else null,
                front = b.front,
                far = b.far.takeUnless { it.isEmpty },
                near = b.near.takeUnless { it.isEmpty },
                details = b.details.takeUnless { it.isEmpty },
                windows = b.windows.toFloatArray(),
                farWindows = b.farWindows.toFloatArray(),
                lantern = b.lantern,
                boatRange = boat,
            )
        }

        private fun mountainsBack(w: Float, h: Float) = Path().apply {
            moveTo(0f, h * 0.78f)
            lineTo(w * 0.16f, h * 0.52f)
            lineTo(w * 0.30f, h * 0.70f)
            lineTo(w * 0.50f, h * 0.42f)
            lineTo(w * 0.68f, h * 0.72f)
            lineTo(w * 0.86f, h * 0.50f)
            lineTo(w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }

        private fun mountainsFront(w: Float, h: Float) = Path().apply {
            moveTo(0f, h * 0.88f)
            lineTo(w * 0.22f, h * 0.66f)
            lineTo(w * 0.42f, h * 0.84f)
            lineTo(w * 0.62f, h * 0.70f)
            lineTo(w * 0.84f, h * 0.88f)
            lineTo(w, h * 0.78f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }

        /** Lomas suaves: y = base + amp·(seno de dos frecuencias). */
        fun groundY(x: Float, w: Float, h: Float, base: Float, amp: Float, phase: Float): Float {
            val t = x / w
            return h * (base + amp * sin(TAU * (t * 0.9f + phase)) + amp * 0.45f * sin(TAU * (t * 2.3f + phase * 1.7f)))
        }

        fun hills(w: Float, h: Float, base: Float, amp: Float, phase: Float) = Path().apply {
            moveTo(0f, groundY(0f, w, h, base, amp, phase))
            val steps = 48
            for (i in 1..steps) {
                val x = w * i / steps
                lineTo(x, groundY(x, w, h, base, amp, phase))
            }
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }

        /** Cabo lejano a la izquierda, sobre el horizonte del mar. */
        private fun headland(w: Float, h: Float) = Path().apply {
            moveTo(0f, h * 0.60f)
            quadraticTo(w * 0.10f, h * 0.58f, w * 0.18f, h * 0.64f)
            quadraticTo(w * 0.22f, h * 0.66f, w * 0.26f, h * HORIZON)
            lineTo(0f, h * HORIZON)
            close()
        }
    }

    /** Ayudante para ir componiendo las formas. Medidas relativas a la altura [h]. */
    private class Builder(val w: Float, val h: Float) {
        var back: Path? = null
        var front: Path? = null
        val far = Path()
        val near = Path()
        val details = Path()
        val windows = ArrayList<Float>()
        val farWindows = ArrayList<Float>()
        var lantern: Offset? = null
        private val rnd = java.util.Random(20_261_105L)

        private fun r(min: Float, max: Float) = min + rnd.nextFloat() * (max - min)

        private fun Path.rect(left: Float, top: Float, right: Float, bottom: Float) = addRect(Rect(left, top, right, bottom))

        private fun Path.roof(left: Float, right: Float, eave: Float, height: Float) {
            moveTo(left - h * 0.006f, eave)
            lineTo((left + right) / 2f, eave - height)
            lineTo(right + h * 0.006f, eave)
            close()
        }

        private fun windowGrid(out: ArrayList<Float>, left: Float, top: Float, right: Float, bottom: Float, chance: Float, gapX: Float, gapY: Float) {
            val ww = h * 0.012f
            val wh = h * 0.017f
            var y = top + h * 0.03f
            while (y + wh < bottom) {
                var x = left + h * 0.018f
                while (x + ww < right - h * 0.012f) {
                    if (rnd.nextFloat() < chance) {
                        out += x; out += y; out += ww; out += wh
                    }
                    x += gapX
                }
                y += gapY
            }
        }

        private fun tree(x: Float, ground: Float, size: Float) {
            details.rect(x - h * 0.006f * size, ground - h * 0.05f * size, x + h * 0.006f * size, ground + h * 0.01f)
            details.addOval(Rect(Offset(x, ground - h * 0.075f * size), h * 0.036f * size))
        }

        private fun cypress(x: Float, ground: Float) {
            details.addOval(Rect(x - h * 0.016f, ground - h * 0.13f, x + h * 0.016f, ground + h * 0.01f))
        }

        fun countryside() {
            val base = 0.81f
            val amp = 0.028f
            val phase = 0.62f
            front = hills(w, h, base, amp, phase)
            fun g(x: Float) = groundY(x, w, h, base, amp, phase)
            tree(w * 0.10f, g(w * 0.10f), 1.1f)
            tree(w * 0.145f, g(w * 0.145f), 0.85f)
            cypress(w * 0.48f, g(w * 0.48f))
            cypress(w * 0.505f, g(w * 0.505f))
            tree(w * 0.90f, g(w * 0.90f), 1f)
            // Casa de campo
            val hx = w * 0.66f
            val gy = g(hx) + h * 0.01f
            val hw = h * 0.13f
            details.rect(hx, gy - h * 0.07f, hx + hw, gy)
            details.roof(hx, hx + hw, gy - h * 0.07f, h * 0.045f)
            windows += hx + hw * 0.62f; windows += gy - h * 0.05f; windows += h * 0.014f; windows += h * 0.018f
        }

        fun coast() {
            // Colina costera a la derecha con un faro; a la izquierda, el mar abierto.
            front = Path().apply {
                moveTo(w * 0.50f, h)
                lineTo(w * 0.50f, h * 0.86f)
                cubicTo(w * 0.60f, h * 0.84f, w * 0.69f, h * 0.72f, w * 0.80f, h * 0.70f)
                cubicTo(w * 0.88f, h * 0.69f, w * 0.95f, h * 0.685f, w, h * 0.69f)
                lineTo(w, h)
                close()
            }
            val lx = w * 0.84f
            val ly = h * 0.697f
            val bw = h * 0.028f
            val tw = h * 0.018f
            val top = ly - h * 0.19f
            details.apply {
                moveTo(lx - bw, ly + h * 0.01f)
                lineTo(lx - tw, top)
                lineTo(lx + tw, top)
                lineTo(lx + bw, ly + h * 0.01f)
                close()
                rect(lx - tw * 1.35f, top - h * 0.006f, lx + tw * 1.35f, top)         // balcón
                rect(lx - tw * 0.85f, top - h * 0.036f, lx + tw * 0.85f, top - h * 0.006f) // linterna
                roof(lx - tw, lx + tw, top - h * 0.036f, h * 0.022f)
            }
            lantern = Offset(lx, top - h * 0.021f)
        }

        fun town(until: Float) {
            val base = 0.81f
            front = hills(w, h, base, 0.012f, 0.15f)
            fun g(x: Float) = groundY(x, w, h, base, 0.012f, 0.15f) + h * 0.008f
            val limit = w * until
            // Fila de atrás: casitas más pequeñas.
            var x = -h * 0.02f
            while (x < limit) {
                val bw = h * r(0.08f, 0.12f)
                val wall = h * r(0.045f, 0.07f)
                val ground = g(x + bw / 2) - h * 0.045f
                far.rect(x, ground - wall, x + bw, ground + h * 0.05f)
                far.roof(x, x + bw, ground - wall, h * r(0.028f, 0.04f))
                if (rnd.nextFloat() < 0.5f) {
                    farWindows += x + bw * 0.4f; farWindows += ground - wall * 0.7f; farWindows += h * 0.01f; farWindows += h * 0.014f
                }
                x += bw + h * r(0.0f, 0.03f)
            }
            // Iglesia con su campanario.
            val cx = (limit * 0.58f).coerceAtLeast(w * 0.3f)
            val cg = g(cx)
            val towerW = h * 0.065f
            val towerTop = cg - h * 0.30f
            near.rect(cx - towerW / 2, towerTop, cx + towerW / 2, cg + h * 0.02f)
            near.roof(cx - towerW / 2, cx + towerW / 2, towerTop, h * 0.075f)
            val naveL = cx + towerW / 2
            val naveR = naveL + h * 0.20f
            near.rect(naveL, cg - h * 0.12f, naveR, cg + h * 0.02f)
            near.roof(naveL, naveR, cg - h * 0.12f, h * 0.055f)
            windows += cx - h * 0.008f; windows += towerTop + h * 0.035f; windows += h * 0.016f; windows += h * 0.026f
            // Casas de delante, dejando sitio a la iglesia.
            x = -h * 0.01f
            var i = 0
            while (x < limit) {
                val bw = h * r(0.12f, 0.18f)
                if (x + bw > cx - towerW && x < naveR + h * 0.01f) {
                    x = naveR + h * 0.02f
                    continue
                }
                val wall = h * r(0.08f, 0.11f)
                val ground = g(x + bw / 2)
                near.rect(x, ground - wall, x + bw, ground + h * 0.03f)
                near.roof(x, x + bw, ground - wall, h * r(0.045f, 0.06f))
                val winY = ground - wall * 0.65f
                windows += x + bw * 0.25f; windows += winY; windows += h * 0.014f; windows += h * 0.02f
                if (bw > h * 0.14f) {
                    windows += x + bw * 0.62f; windows += winY; windows += h * 0.014f; windows += h * 0.02f
                }
                if (i % 3 == 1) tree(x + bw + h * 0.02f, ground + h * 0.01f, 0.9f)
                x += bw + h * r(0.005f, 0.05f)
                i++
            }
        }

        fun city(until: Float) {
            val limit = w * until
            // Fila de atrás.
            var x = -h * 0.03f
            while (x < limit) {
                val bw = h * r(0.10f, 0.18f)
                val top = h * r(0.60f, 0.70f)
                far.rect(x, top, x + bw, h)
                windowGrid(farWindows, x, top, x + bw, h * 0.92f, 0.22f, h * 0.034f, h * 0.044f)
                x += bw + h * r(0.0f, 0.02f)
            }
            // Edificio con cúpula y torre con aguja (sin copiar ningún monumento concreto).
            val domeX = limit * 0.30f
            val domeTop = h * 0.69f
            near.rect(domeX - h * 0.10f, domeTop, domeX + h * 0.10f, h)
            near.addOval(Rect(Offset(domeX, domeTop), h * 0.07f))
            near.rect(domeX - h * 0.008f, domeTop - h * 0.10f, domeX + h * 0.008f, domeTop - h * 0.065f)
            val spireX = limit * 0.72f
            val spireTop = h * 0.52f
            near.rect(spireX - h * 0.026f, spireTop, spireX + h * 0.026f, h)
            near.roof(spireX - h * 0.026f, spireX + h * 0.026f, spireTop, h * 0.09f)
            windows += spireX - h * 0.007f; windows += spireTop + h * 0.03f; windows += h * 0.014f; windows += h * 0.024f
            // Fila de delante, sin tapar los dos edificios singulares.
            x = -h * 0.02f
            while (x < limit) {
                val bw = h * r(0.10f, 0.20f)
                val busy = (x < domeX + h * 0.10f && x + bw > domeX - h * 0.10f) || (x < spireX + h * 0.03f && x + bw > spireX - h * 0.03f)
                if (!busy) {
                    val top = h * r(0.67f, 0.80f)
                    near.rect(x, top, x + bw, h)
                    windowGrid(windows, x, top, x + bw, h * 0.94f, 0.32f, h * 0.03f, h * 0.04f)
                }
                x += bw + h * r(0.0f, 0.015f)
            }
            windowGrid(windows, domeX - h * 0.10f, domeTop, domeX + h * 0.10f, h * 0.94f, 0.3f, h * 0.03f, h * 0.04f)
        }

        fun metropolis(until: Float) {
            val limit = w * until
            // Fila de atrás: rascacielos más claros.
            var x = -h * 0.03f
            while (x < limit) {
                val bw = h * r(0.07f, 0.12f)
                val top = h * r(0.50f, 0.64f)
                far.rect(x, top, x + bw, h)
                windowGrid(farWindows, x, top, x + bw, h * 0.92f, 0.2f, h * 0.026f, h * 0.036f)
                x += bw + h * r(0.01f, 0.04f)
            }
            // Fila de delante: torres de alturas variadas, alguna escalonada y una con antena.
            x = -h * 0.02f
            var tallest = -1f
            var tallestTop = h
            var tallestW = 0f
            while (x < limit) {
                val bw = h * r(0.07f, 0.13f)
                val top = h * r(0.58f, 0.78f)
                near.rect(x, top, x + bw, h)
                if (rnd.nextFloat() < 0.35f) {
                    val inset = bw * 0.18f
                    near.rect(x + inset, top - h * 0.035f, x + bw - inset, top)
                }
                windowGrid(windows, x, top, x + bw, h * 0.94f, 0.36f, h * 0.026f, h * 0.034f)
                if (top < tallestTop) {
                    tallestTop = top
                    tallest = x
                    tallestW = bw
                }
                x += bw + h * r(0.0f, 0.03f)
            }
            // Una torre singular bien alta en el centro del perfil.
            val tx = limit * 0.56f
            val tw = h * 0.075f
            val tTop = h * 0.44f
            near.rect(tx - tw / 2, tTop, tx + tw / 2, h)
            near.rect(tx - tw * 0.32f, tTop - h * 0.04f, tx + tw * 0.32f, tTop)
            near.rect(tx - h * 0.003f, tTop - h * 0.10f, tx + h * 0.003f, tTop - h * 0.04f)
            windowGrid(windows, tx - tw / 2, tTop, tx + tw / 2, h * 0.94f, 0.4f, h * 0.024f, h * 0.032f)
            if (tallest >= 0f) near.rect(tallest + tallestW / 2 - h * 0.003f, tallestTop - h * 0.06f, tallest + tallestW / 2 + h * 0.003f, tallestTop)
        }
    }
}

/** Dibuja el paisaje (fondo, mar, primer plano, ventanas, faro y velero). */
private fun DrawScope.drawScene(layout: SceneLayout, colors: LandscapeColors, clock: SkyClock, lit: Boolean, sun: Offset) {
    val w = size.width
    val h = size.height
    layout.seaHorizon?.let { horizon ->
        drawRect(colors.sea, Offset(0f, horizon), Size(w, h - horizon))
        // Destellos del agua que se desplazan despacio; bajo el sol o la luna, un reflejo.
        val drift = clock.drift.value
        for (row in 0 until 5) {
            val y = horizon + h * (0.03f + row * 0.034f)
            for (k in 0 until 3) {
                val t = ((drift * (1.5f + row * 0.3f) + k / 3f + row * 0.17f) % 1f)
                val x = t * (w + h * 0.3f) - h * 0.15f
                drawLine(colors.glint, Offset(x, y), Offset(x + h * (0.06f + 0.02f * (row % 2)), y), strokeWidth = h * 0.006f, cap = StrokeCap.Round)
            }
        }
        drawLine(colors.glint, Offset(sun.x - h * 0.08f, horizon + h * 0.02f), Offset(sun.x + h * 0.08f, horizon + h * 0.02f), strokeWidth = h * 0.008f, cap = StrokeCap.Round)
    }
    layout.back?.let { drawPath(it, colors.back) }
    layout.boatRange?.let { range -> drawBoat(range, colors.detail, clock, layout.seaHorizon ?: h * HORIZON) }
    layout.far?.let { drawPath(it, colors.far) }
    if (lit) drawWindows(layout.farWindows, colors.window, colors.windowAlpha * 0.55f, clock)
    layout.front?.let { drawPath(it, colors.front) }
    layout.near?.let { drawPath(it, colors.front) }
    layout.details?.let { drawPath(it, colors.detail) }
    if (lit) drawWindows(layout.windows, colors.window, colors.windowAlpha, clock)
    if (lit) layout.lantern?.let { drawLighthouse(it, colors.window, clock) }
}

private fun DrawScope.drawWindows(rects: FloatArray, color: Color, alpha: Float, clock: SkyClock) {
    var i = 0
    var n = 0
    while (i + 3 < rects.size) {
        // Una de cada nueve ventanas «respira» muy despacio: la ciudad parece viva sin distraer.
        val a = if (n % 9 == 4) alpha * (0.55f + 0.45f * sin(TAU * (clock.drift.value * 3f + n * 0.37f))) else alpha
        drawRect(color.copy(alpha = a.coerceIn(0f, 1f)), Offset(rects[i], rects[i + 1]), Size(rects[i + 2], rects[i + 3]))
        i += 4
        n++
    }
}

private fun DrawScope.drawLighthouse(lantern: Offset, color: Color, clock: SkyClock) {
    val h = size.height
    val pulse = 0.6f + 0.4f * sin(TAU * clock.twinkle.value)
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.55f * pulse), color.copy(alpha = 0f)), center = lantern, radius = h * 0.07f),
        radius = h * 0.07f,
        center = lantern,
    )
    // Haz de luz que barre despacio hacia el mar.
    val angle = PI.toFloat() + 0.18f * sin(TAU * clock.rotate.value)
    val len = size.width * 0.45f
    val spread = 0.045f
    val beam = Path().apply {
        moveTo(lantern.x, lantern.y)
        lineTo(lantern.x + cos(angle - spread) * len, lantern.y + sin(angle - spread) * len)
        lineTo(lantern.x + cos(angle + spread) * len, lantern.y + sin(angle + spread) * len)
        close()
    }
    drawPath(
        beam,
        Brush.linearGradient(
            listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)),
            start = lantern,
            end = Offset(lantern.x + cos(angle) * len, lantern.y + sin(angle) * len),
        ),
    )
    drawCircle(color.copy(alpha = 0.95f), radius = h * 0.008f, center = lantern)
}

/** Velero que va y viene muy despacio (90 s) y se mece con las olas. */
private fun DrawScope.drawBoat(range: ClosedFloatingPointRange<Float>, color: Color, clock: SkyClock, horizon: Float) {
    val w = size.width
    val h = size.height
    val t = 0.5f - 0.5f * cos(TAU * clock.drift.value)
    val x = w * (range.start + (range.endInclusive - range.start) * t)
    val y = horizon + h * 0.07f + h * 0.004f * sin(TAU * clock.twinkle.value)
    val hull = h * 0.07f
    val boat = Path().apply {
        moveTo(x - hull / 2, y)
        lineTo(x + hull / 2, y)
        lineTo(x + hull * 0.36f, y + h * 0.018f)
        lineTo(x - hull * 0.36f, y + h * 0.018f)
        close()
        // Vela mayor y foque
        moveTo(x - h * 0.003f, y - h * 0.004f)
        lineTo(x - h * 0.003f, y - h * 0.075f)
        lineTo(x - hull * 0.42f, y - h * 0.004f)
        close()
        moveTo(x + h * 0.003f, y - h * 0.004f)
        lineTo(x + h * 0.003f, y - h * 0.06f)
        lineTo(x + hull * 0.32f, y - h * 0.004f)
        close()
    }
    drawPath(boat, color)
}

private const val TAU = (2 * PI).toFloat()

/** Altura del horizonte del mar (fracción de la altura). */
private const val HORIZON = 0.66f


// ───────────────────────────── Carátula del aviso de radio y TV ─────────────────────────────

/**
 * Carátula cuadrada para el aviso multimedia del sistema (y la «isla» de algunos móviles): el paisaje de «Mi ciudad»
 * en colores claros de WakeAgenda, con el sol o la luna según la hora y, delante, una tarjeta blanca con el icono de
 * la radio o de la tele en naranja.
 */
fun renderMediaArtwork(scene: SceneSpec, tv: Boolean, hour: Int, size: Int = 512): ImageBitmap {
    val image = ImageBitmap(size, size)
    val palette = paletteFor(dayPeriodFor(hour), hour, dark = false)
    val still = SkyClock(mutableFloatStateOf(0.35f), mutableFloatStateOf(0.5f), mutableFloatStateOf(0.4f), mutableFloatStateOf(0.1f))
    val area = Size(size.toFloat(), size.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), area) {
        val w = area.width
        val h = area.height
        drawRect(Brush.verticalGradient(palette.sky))
        val sun = Offset(w * 0.80f, h * 0.20f)
        drawCircle(
            Brush.radialGradient(listOf(palette.sunGlow.copy(alpha = 0.8f), palette.sunGlow.copy(alpha = 0f)), center = sun, radius = h * 0.45f),
            radius = h * 0.45f,
            center = sun,
        )
        val r = h * 0.07f
        if (palette.isNight) {
            val moon = Path().apply { addOval(Rect(sun, r)) }
            val cut = Path().apply { addOval(Rect(Offset(sun.x + r * 0.55f, sun.y - r * 0.2f), r * 0.9f)) }
            drawPath(Path.combine(PathOperation.Difference, moon, cut), palette.sunColor)
        } else {
            drawCircle(palette.sunColor, radius = r, center = sun)
        }
        drawScene(SceneLayout.build(scene, w, h), LandscapeColors(palette, dark = false), still, lit = palette.isNight, sun = sun)

        // Tarjeta blanca con sombra suave y el icono en naranja WakeAgenda.
        val card = w * 0.46f
        val topLeft = Offset((w - card) / 2f, h * 0.17f)
        val corner = CornerRadius(card * 0.24f)
        drawRoundRect(Color.Black.copy(alpha = 0.10f), topLeft + Offset(0f, card * 0.05f), Size(card, card), corner)
        drawRoundRect(Color.White.copy(alpha = 0.95f), topLeft, Size(card, card), corner)
        val c = topLeft + Offset(card / 2f, card / 2f)
        val ink = Brush.linearGradient(listOf(Color(0xFFFFA24D), Color(0xFFFF6A1A)), start = topLeft, end = topLeft + Offset(card, card))
        val stroke = Stroke(width = card * 0.075f, cap = StrokeCap.Round)
        if (tv) {
            val sw = card * 0.58f
            val sh = card * 0.40f
            val screenTop = Offset(c.x - sw / 2f, c.y - sh / 2f + card * 0.06f)
            drawRoundRect(ink, screenTop, Size(sw, sh), CornerRadius(card * 0.08f), style = stroke)
            drawLine(ink, Offset(c.x, screenTop.y), Offset(c.x - card * 0.13f, screenTop.y - card * 0.15f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(ink, Offset(c.x, screenTop.y), Offset(c.x + card * 0.13f, screenTop.y - card * 0.15f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            val play = Path().apply {
                val pc = Offset(c.x + card * 0.015f, screenTop.y + sh / 2f)
                moveTo(pc.x - card * 0.06f, pc.y - card * 0.075f)
                lineTo(pc.x + card * 0.08f, pc.y)
                lineTo(pc.x - card * 0.06f, pc.y + card * 0.075f)
                close()
            }
            drawPath(play, ink)
        } else {
            // Antena que emite: punto y dos ondas a cada lado.
            drawCircle(ink, radius = card * 0.07f, center = c)
            for (k in 1..2) {
                val rr = card * (0.11f + 0.11f * k)
                val box = Rect(c, rr)
                drawArc(ink, startAngle = -40f, sweepAngle = 80f, useCenter = false, topLeft = box.topLeft, size = box.size, style = stroke)
                drawArc(ink, startAngle = 140f, sweepAngle = 80f, useCenter = false, topLeft = box.topLeft, size = box.size, style = stroke)
            }
        }
    }
    return image
}
