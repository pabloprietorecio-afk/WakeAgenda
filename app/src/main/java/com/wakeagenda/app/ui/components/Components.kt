package com.wakeagenda.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.ui.theme.BlueLight
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.BlueViolet
import com.wakeagenda.app.ui.theme.ErrorRed
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeDeep
import com.wakeagenda.app.ui.theme.OrangeLight
import com.wakeagenda.app.ui.theme.Pink
import java.time.DayOfWeek

/** Altura mínima de los controles principales: grandes e intuitivos. */
val BigControlHeight = 72.dp

private val ShadowTint = Color(0x332F5BA8)
private val dayLetters = listOf("L", "M", "X", "J", "V", "S", "D")

enum class ButtonStyle { Orange, Blue, Green, Danger, Soft }

private fun ButtonStyle.brush(): Brush = when (this) {
    ButtonStyle.Orange -> Brush.horizontalGradient(listOf(OrangeLight, OrangeDeep))
    ButtonStyle.Blue -> Brush.horizontalGradient(listOf(BlueLight, BlueViolet))
    ButtonStyle.Green -> Brush.horizontalGradient(listOf(Color(0xFF2DBE6C), Green))
    ButtonStyle.Danger -> Brush.horizontalGradient(listOf(Pink, ErrorRed))
    ButtonStyle.Soft -> Brush.horizontalGradient(listOf(BlueSoft, BlueSoft))
}

private fun ButtonStyle.glow(): Color = when (this) {
    ButtonStyle.Orange -> Color(0x66FF7A1A)
    ButtonStyle.Blue -> Color(0x662F7BF5)
    ButtonStyle.Green -> Color(0x6622A559)
    ButtonStyle.Danger -> Color(0x66E5484D)
    ButtonStyle.Soft -> Color.Transparent
}

/** Botón grande con degradado y microanimación de pulsación. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Orange,
    icon: ImageVector? = null,
    enabled: Boolean = true,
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
            .heightIn(min = BigControlHeight)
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
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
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
        }
    }
}

/** Tarjeta clara con esquinas amplias y sombra suave azulada. */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surface,
    contentPadding: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = ShadowTint, spotColor = ShadowTint)
            .clip(shape)
            .background(container)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
    ) { content() }
}

/** Fondo de pantalla: degradado muy suave del azul cielo a un blanco cálido. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(colors.background, lerp(colors.background, Color(0xFFFFF4EA), 0.55f))),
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
fun ScreenHeader(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 16.dp, bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun WakeLogo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(Color.White.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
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
                "Despierta · Organiza · Vive mejor",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Ilustración de amanecer (montañas y sol) dibujada con Canvas; se funde con el fondo. */
@Composable
fun SunriseHeader(modifier: Modifier = Modifier) {
    val fade = MaterialTheme.colorScheme.background
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFFBFDDFF), Color(0xFFFFE3C8), Color(0xFFFFF3E6))))

        val sun = Offset(w * 0.78f, h * 0.55f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xCCFFE08A), Color(0x00FFE08A)), center = sun, radius = h * 0.75f),
            radius = h * 0.75f,
            center = sun,
        )
        drawCircle(Color(0xFFFFD36B), radius = h * 0.085f, center = sun)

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
        drawPath(back, Color(0xFFB4D2F2))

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
        drawPath(front, Color(0xFF93BDE8))

        drawRect(
            Brush.verticalGradient(
                colors = listOf(Color.Transparent, fade),
                startY = h * 0.55f,
                endY = h,
            ),
        )
    }
}

/** Círculos de los días de la semana (L M X J V S D). Si [onToggle] es null, son solo informativos. */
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
                    dayLetters[day.value - 1],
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
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(2).forEach { rowOptions ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                rowOptions.forEach { (value, label) ->
                    val isSelected = value == selected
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
