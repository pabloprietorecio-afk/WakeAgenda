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
    tr("L", "M", "L", "M", "L", "月"),
    tr("M", "T", "M", "D", "M", "火"),
    tr("X", "W", "M", "M", "M", "水"),
    tr("J", "T", "J", "D", "G", "木"),
    tr("V", "F", "V", "F", "V", "金"),
    tr("S", "S", "S", "S", "S", "土"),
    tr("D", "S", "D", "S", "D", "日"),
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

/** Fondo de pantalla: degradado muy suave del azul cielo a un blanco cálido. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (LocalDarkTheme.current) Color(0xFF16101F) else Color(0xFFFFF4EA)
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(colors.background, lerp(colors.background, tint, 0.55f))),
        ),
    ) { content() }
}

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
                // Nunca en vertical letra a letra, aunque a la derecha haya poco sitio.
                maxLines = 1,
                softWrap = false,
            )
            Text(
                tr(
                    "Despierta · Organiza · Vive mejor",
                    "Wake up · Organize · Live better",
                    "Réveille-toi · Organise-toi · Vis mieux",
                    "Aufwachen · Organisieren · Besser leben",
                    "Svegliati · Organizzati · Vivi meglio",
                    "起きる · 整える · よりよく生きる",
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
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
