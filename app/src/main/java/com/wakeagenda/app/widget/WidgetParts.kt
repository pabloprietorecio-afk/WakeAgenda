package com.wakeagenda.app.widget

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.wakeagenda.app.R
import com.wakeagenda.app.domain.model.EventCategory

/** Botones y piezas comunes de los widgets, con el estilo plano de la app: toques de 44 dp como mínimo. */

/** Fondo del widget: superficie de la app con las esquinas del sistema (las del lanzador, distintas en cada móvil). */
internal fun GlanceModifier.widgetRoot(background: ColorProvider): GlanceModifier =
    fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(android.R.dimen.system_app_widget_background_radius)
        .background(background)

@Composable
internal fun WidgetIcon(
    @DrawableRes icon: Int,
    tint: ColorProvider,
    size: Dp,
    description: String? = null,
    modifier: GlanceModifier = GlanceModifier,
) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = description,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

/** Botón redondo con solo icono (+, micrófono…). */
@Composable
internal fun RoundIconButton(
    @DrawableRes icon: Int,
    description: String,
    background: ColorProvider,
    tint: ColorProvider,
    onClick: Action,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier = GlanceModifier
            .size(size)
            .cornerRadius(size / 2)
            .background(background)
            .clickable(onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // La descripción va en el botón (lo que enfoca TalkBack), no repetida en el icono.
        WidgetIcon(icon, tint, iconSize)
    }
}

/** Botón con texto (y un icono opcional delante), 44 dp de alto salvo que se pida otro [height]. */
@Composable
internal fun PillButton(
    text: String,
    background: ColorProvider,
    content: ColorProvider,
    onClick: Action,
    modifier: GlanceModifier = GlanceModifier,
    @DrawableRes icon: Int? = null,
    height: Dp = 44.dp,
    iconSize: Dp = 18.dp,
    textSize: TextUnit = 14.sp,
) {
    Box(
        modifier = modifier
            .height(height)
            .cornerRadius(height / 2)
            .background(background)
            .clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.padding(horizontal = 12.dp)) {
            if (icon != null) {
                WidgetIcon(icon, content, iconSize)
                Spacer(GlanceModifier.width(6.dp))
            }
            Text(
                text = text,
                maxLines = 1,
                style = TextStyle(color = content, fontSize = textSize, fontWeight = FontWeight.Bold),
            )
        }
    }
}

/** Píldora informativa (no se pulsa): «Mañana», «Hoy»… */
@Composable
internal fun Chip(text: String, background: ColorProvider, content: ColorProvider) {
    Box(
        modifier = GlanceModifier.height(28.dp).cornerRadius(14.dp).background(background).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, maxLines = 1, style = TextStyle(color = content, fontSize = 12.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
internal fun Label(
    text: String,
    color: ColorProvider,
    size: TextUnit,
    bold: Boolean = false,
    maxLines: Int = 1,
    modifier: GlanceModifier = GlanceModifier,
    center: Boolean = false,
) {
    Text(
        text = text,
        maxLines = maxLines,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
        ),
    )
}

/** Hueco vertical. */
@Composable
internal fun VSpace(height: Dp) = Spacer(GlanceModifier.height(height))

/** Hueco horizontal. */
@Composable
internal fun HSpace(width: Dp) = Spacer(GlanceModifier.width(width))

/** Icono de cada categoría de evento (los mismos dibujos que en la agenda). */
@DrawableRes
internal fun EventCategory.widgetIcon(): Int = when (this) {
    EventCategory.PERSONAL -> R.drawable.ic_widget_cat_personal
    EventCategory.WORK -> R.drawable.ic_widget_cat_work
    EventCategory.HEALTH -> R.drawable.ic_widget_cat_health
    EventCategory.TRAVEL -> R.drawable.ic_widget_cat_travel
    EventCategory.STUDIES -> R.drawable.ic_widget_cap
    EventCategory.FAMILY -> R.drawable.ic_widget_cat_family
    EventCategory.BIRTHDAY -> R.drawable.ic_widget_cat_birthday
    EventCategory.ANNIVERSARY -> R.drawable.ic_widget_cat_anniversary
}
