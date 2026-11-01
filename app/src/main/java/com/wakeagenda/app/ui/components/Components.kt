package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.tr
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import com.wakeagenda.app.ui.util.DayPeriod
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.ui.theme.BlueLight
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.LocalDarkTheme
import com.wakeagenda.app.ui.theme.BlueViolet
import com.wakeagenda.app.ui.theme.ErrorRed
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeDeep
import com.wakeagenda.app.ui.theme.OrangeLight
import com.wakeagenda.app.ui.theme.Pink
import java.time.DayOfWeek

/** Altura mínima de los controles principales: grandes e intuitivos, pero sin robar espacio al contenido. */
val BigControlHeight = 60.dp

/** Altura mínima de los botones compactos (diálogos, filas con varios botones). */
private val CompactControlHeight = 46.dp

private val ShadowTint = Color(0x332F5BA8)
/** Inicial de cada día, de lunes a domingo, en el idioma activo (L M X J V S D · M T W T F S S · L M M J V S D · M D M D F S S · L M M G V S D). */
private fun dayLetters(): List<String> = listOf(
    tr("L", "M", "L", "M", "L"),
    tr("M", "T", "M", "D", "M"),
    tr("X", "W", "M", "M", "M"),
    tr("J", "T", "J", "D", "G"),
    tr("V", "F", "V", "F", "V"),
    tr("S", "S", "S", "S", "S"),
    tr("D", "S", "D", "S", "D"),
)

enum class ButtonStyle { Orange, Blue, Green, Danger, Soft }

@Composable
private fun ButtonStyle.brush(): Brush = when (this) {
    ButtonStyle.Orange -> Brush.horizontalGradient(listOf(OrangeLight, OrangeDeep))
    ButtonStyle.Blue -> Brush.horizontalGradient(listOf(BlueLight, BlueViolet))
    ButtonStyle.Green -> Brush.horizontalGradient(listOf(Color(0xFF2DBE6C), Green))
    ButtonStyle.Danger -> Brush.horizontalGradient(listOf(Pink, ErrorRed))
    ButtonStyle.Soft -> Brush.horizontalGradient(listOf(BlueSoft, BlueSoft))
}

@Composable
private fun ButtonStyle.glow(): Color = when (this) {
    ButtonStyle.Orange -> Orange.copy(alpha = 0.4f)
    ButtonStyle.Blue -> Color(0x662F7BF5)
    ButtonStyle.Green -> Color(0x6622A559)
    ButtonStyle.Danger -> Color(0x66E5484D)
    ButtonStyle.Soft -> Color.Transparent
}

/**
 * Botón grande con degradado y microanimación de pulsación.
 * Con [dropdown] muestra una flecha ▾ a la derecha para indicar que abre un menú desplegable.
 */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Orange,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    dropdown: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "bigButtonScale",
    )
    val shape = RoundedCornerShape(30.dp)
    val contentColor = if (style == ButtonStyle.Soft) MaterialTheme.colorScheme.onSurface else Color.White
    Box(
        modifier = modifier
            .heightIn(min = if (compact) CompactControlHeight else BigControlHeight)
            .scale(scale)
            .alpha(if (enabled) 1f else 0.5f)
            .shadow(
                elevation = if (style == ButtonStyle.Soft) 0.dp else 10.dp,
                shape = shape,
                ambientColor = style.glow(),
                spotColor = style.glow(),
            )
            .clip(shape)
            .background(style.brush())
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = if (dropdown) Role.DropdownList else Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Con flecha, el contenido se reserva sitio a ambos lados para seguir centrado sin pisar la flecha.
        Row(
            modifier = if (dropdown) Modifier.padding(horizontal = 32.dp) else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
        }
        if (dropdown) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.align(Alignment.CenterEnd).size(30.dp),
            )
        }
    }
}

/** Botón cuadrado redondeado con solo un icono (p. ej. la papelera roja junto a «Editar»). */
@Composable
fun IconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Danger,
    tint: Color = Color.White,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .size(CompactControlHeight)
            .shadow(8.dp, shape, ambientColor = style.glow(), spotColor = style.glow())
            .clip(shape)
            .background(style.brush())
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(26.dp))
    }
}

/**
 * Tarjeta clara con esquinas amplias y sombra suave azulada.
 * [onLongClick] añade la pulsación larga (por ejemplo para empezar a seleccionar) y
 * [borderColor] resalta la tarjeta con un borde grueso (tarjeta seleccionada).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surface,
    contentPadding: Dp = 18.dp,
    onLongClick: (() -> Unit)? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val dark = LocalDarkTheme.current
    val shadowColor = if (dark) Color(0x99000000) else ShadowTint
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(if (dark) 4.dp else 6.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(container)
            .then(if (dark) Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape) else Modifier)
            .then(
                when {
                    onLongClick != null -> Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick)
                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                },
            )
            .then(if (borderColor != null) Modifier.border(3.dp, borderColor, shape) else Modifier)
            .padding(contentPadding),
    ) { content() }
}

/**
 * Fondo de pantalla: degradado muy suave del azul cielo a un blanco cálido y, encima, las escenas pastel animadas de
 * la bienvenida (más tenues para no estorbar a la lectura). [animated] = false deja solo el degradado.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier, animated: Boolean = true, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (LocalDarkTheme.current) Color(0xFF16101F) else Color(0xFFFFF4EA)
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(colors.background, lerp(colors.background, tint, 0.55f))),
        ),
    ) {
        if (animated) {
            com.wakeagenda.app.ui.welcome.WelcomeBackground(Modifier.fillMaxSize(), intensity = BACKGROUND_INTENSITY)
        }
        content()
    }
}

/** Cuánto se ve el fondo animado en las pantallas de uso diario (1 = como en la bienvenida). */
private const val BACKGROUND_INTENSITY = 0.55f

/** Icono dentro de un círculo de color suave. */
@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}

@Composable
fun ScreenHeader(title: String, subtitle: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.padding(top = 6.dp)) { trailing() }
        }
    }
}

@Composable
fun WakeLogo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                .border(3.dp, Orange, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Alarm, contentDescription = null, tint = Orange, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) { append("Wake") }
                    withStyle(SpanStyle(color = Orange)) { append("Agenda") }
                },
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                tr(
                    "Despierta · Organiza · Vive mejor",
                    "Wake up · Organize · Live better",
                    "Réveille-toi · Organise-toi · Vis mieux",
                    "Aufwachen · Organisieren · Besser leben",
                    "Svegliati · Organizzati · Vivi meglio",
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private class HeaderPalette(
    val sky: List<Color>,
    val sunColor: Color,
    val sunGlow: Color,
    val sunAt: Offset,
    val backRange: Color,
    val frontRange: Color,
    val isNight: Boolean = false,
)

private fun paletteFor(period: DayPeriod, hour: Int, dark: Boolean): HeaderPalette = if (dark) darkPaletteFor(period, hour) else lightPaletteFor(period, hour)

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

/** Ilustración de cabecera (montañas, sol o luna) que cambia con la franja: mañana, tarde o noche. */
@Composable
fun SunriseHeader(
    modifier: Modifier = Modifier,
    period: DayPeriod = DayPeriod.MORNING,
    hour: Int = 9,
    sky: SkyKind = SkyKind.CLEAR,
    windy: Boolean = false,
) {
    val fade = MaterialTheme.colorScheme.background
    val dark = LocalDarkTheme.current
    val palette = paletteFor(period, hour, dark)
    val clock = rememberSkyClock()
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
    Canvas(modifier) {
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
            val moon = Path().apply { addOval(androidx.compose.ui.geometry.Rect(sun, r)) }
            val cut = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(sun.x + r * 0.55f, sun.y - r * 0.2f), r * 0.9f))
            }
            drawPath(
                Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moon, cut),
                palette.sunColor.copy(alpha = sunVisibility),
            )
        } else {
            drawCircle(palette.sunColor.copy(alpha = sunVisibility), radius = h * 0.085f, center = sun)
            if (!covered) drawSunRays(sun, h * 0.085f, palette.sunColor, clock, sunVisibility)
        }
        if (cloudCount > 0) drawDriftingClouds(cloudCount, clock, cloudColor)
        if (sky == SkyKind.FOG) drawFog(clock, Color.White.copy(alpha = if (dark) 0.14f else 0.45f))

        val back = Path().apply {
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
        drawPath(back, palette.backRange)

        val front = Path().apply {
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
        drawPath(front, palette.frontRange)

        when (sky) {
            SkyKind.RAIN -> drawRain(clock, heavy = false)
            SkyKind.STORM -> { drawRain(clock, heavy = true); drawLightning(clock) }
            SkyKind.SNOW -> drawSnow(clock)
            else -> Unit
        }
        if (windy) drawWindLeaves(clock)

        drawRect(
            Brush.verticalGradient(
                colors = listOf(Color.Transparent, fade),
                startY = h * 0.55f,
                endY = h,
            ),
        )
    }
}

/** Círculos de los días de la semana (con la inicial de cada día en el idioma activo). Si [onToggle] es null, son solo informativos. */
@Composable
fun DayCircles(
    mask: Int,
    modifier: Modifier = Modifier,
    onToggle: ((DayOfWeek) -> Unit)? = null,
    textSize: Int = 16,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            val selected = (mask and (1 shl (day.value - 1))) != 0
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(if (selected) Orange else MaterialTheme.colorScheme.surface)
                    .border(
                        BorderStroke(1.dp, if (selected) Orange else MaterialTheme.colorScheme.outline),
                        CircleShape,
                    )
                    .then(if (onToggle != null) Modifier.clickable { onToggle(day) } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    dayLetters()[day.value - 1],
                    fontSize = textSize.sp,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Opciones en dos columnas con botones grandes. */
@Composable
fun <T> BigChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Orange,
) = ChoiceGrid(options, { it == selected }, onSelect, modifier, accent)

/** Como [BigChoiceRow] pero se pueden marcar varias opciones a la vez (cada pulsación marca o desmarca la suya). */
@Composable
fun <T> BigMultiChoiceRow(
    options: List<Pair<T, String>>,
    selected: Set<T>,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Orange,
) = ChoiceGrid(options, { it in selected }, onToggle, modifier, accent)

@Composable
private fun <T> ChoiceGrid(
    options: List<Pair<T, String>>,
    isChosen: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier,
    accent: Color,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(2).forEach { rowOptions ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                rowOptions.forEach { (value, label) ->
                    val isSelected = isChosen(value)
                    Surface(
                        onClick = { onSelect(value) },
                        shape = RoundedCornerShape(22.dp),
                        color = if (isSelected) accent else MaterialTheme.colorScheme.surface,
                        contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                            Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
                if (rowOptions.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun appSwitchColors(accent: Color = Orange): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = accent,
    checkedBorderColor = accent,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = MaterialTheme.colorScheme.outline,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
)
