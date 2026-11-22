package com.wakeagenda.app.ui.agenda

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.R
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventArt
import com.wakeagenda.app.domain.model.EventArtPicker
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.Season
import com.wakeagenda.app.domain.model.seasonOf
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.alarms.SelectionMark
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeDeep
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/*
 * Lista de eventos con formato «Programación» (como la de Google Calendar, con diseño propio): la fecha en una columna
 * a la izquierda, tarjetas ilustradas según el tema del evento, línea de «ahora», rótulos de semana y cabecera de mes.
 */

/** Tinta oscura sobre las ilustraciones (todas son de fondo claro, también en el modo oscuro). */
internal val ArtInk = Color(0xFF1B2440)
private val ArtInkSoft = Color(0xFF39445E)

/** Dibujo y color de fondo (el de su lado izquierdo, donde va el texto) de cada tema. */
internal class ArtStyle(@DrawableRes val image: Int, val background: Color)

/** Dibujo y color de fondo de un tema (también lo usan los pósits de las notas). */
internal fun EventArt.style(): ArtStyle = when (this) {
    EventArt.DELIVERY -> ArtStyle(R.drawable.art_card_delivery, Color(0xFFDDEEF8))
    EventArt.BIRTHDAY -> ArtStyle(R.drawable.art_card_birthday, Color(0xFFFCE5F1))
    EventArt.DINNER -> ArtStyle(R.drawable.art_card_dinner, Color(0xFFF5E3CC))
    EventArt.FEAST -> ArtStyle(R.drawable.art_card_feast, Color(0xFFFAE2C6))
    EventArt.TRAVEL -> ArtStyle(R.drawable.art_card_travel, Color(0xFFD6EBFA))
    EventArt.HEALTH -> ArtStyle(R.drawable.art_card_health, Color(0xFFE0F2F0))
    EventArt.WORK -> ArtStyle(R.drawable.art_card_work, Color(0xFFECE9FC))
    EventArt.PERSONAL -> ArtStyle(R.drawable.art_card_personal, Color(0xFFE6EEFA))
    EventArt.FAMILY -> ArtStyle(R.drawable.art_card_family, Color(0xFFDCEFF1))
    EventArt.STUDY -> ArtStyle(R.drawable.art_card_study, Color(0xFFEDEFFB))
    EventArt.HOLIDAY -> ArtStyle(R.drawable.art_card_holiday, Color(0xFFFCE6EB))
    EventArt.CAR -> ArtStyle(R.drawable.art_card_car, Color(0xFFE7ECF2))
    EventArt.TIME_CHANGE -> ArtStyle(R.drawable.art_card_time_change, Color(0xFFFDEBD0))
    EventArt.SPORT -> ArtStyle(R.drawable.art_card_sport, Color(0xFFE2F3E8))
    EventArt.SHOW -> ArtStyle(R.drawable.art_card_show, Color(0xFFF6E3EA))
    EventArt.PET -> ArtStyle(R.drawable.art_card_pet, Color(0xFFFDEFDD))
    EventArt.SHOPPING -> ArtStyle(R.drawable.art_card_shopping, Color(0xFFF2E9FB))
    EventArt.HOME -> ArtStyle(R.drawable.art_card_home, Color(0xFFE6EFF5))
    EventArt.ADMIN -> ArtStyle(R.drawable.art_card_admin, Color(0xFFEDF0F5))
    EventArt.BEAUTY -> ArtStyle(R.drawable.art_card_beauty, Color(0xFFFCE9EF))
    EventArt.NOTE -> ArtStyle(R.drawable.art_card_note, Color(0xFFFFF4D9))
    EventArt.IDEA -> ArtStyle(R.drawable.art_card_idea, Color(0xFFFFF1DE))
    EventArt.CONTACT -> ArtStyle(R.drawable.art_card_contact, Color(0xFFE3F4EB))
}

/** Dibujo del evento (según su título o su categoría). */
@DrawableRes
internal fun Event.artImage(): Int = EventArtPicker.pick(title, category).style().image

private class SeasonStyle(@DrawableRes val image: Int, val background: Color, val ink: Color, val inkSoft: Color)

private fun Season.style(): SeasonStyle = when (this) {
    Season.WINTER -> SeasonStyle(R.drawable.art_month_winter, Color(0xFFC9DFF3), Color(0xFF22324A), Color(0xFF3E5068))
    Season.SPRING -> SeasonStyle(R.drawable.art_month_spring, Color(0xFFCDEBFB), Color(0xFF22324A), Color(0xFF3E5068))
    Season.SUMMER -> SeasonStyle(R.drawable.art_month_summer, Color(0xFFA9DDF6), Color(0xFF123247), Color(0xFF2E4D60))
    Season.AUTUMN -> SeasonStyle(R.drawable.art_month_autumn, Color(0xFFF7C08F), Color(0xFF3D2A33), Color(0xFF5A3B45))
}

private fun pattern(es: String, en: String, fr: String, de: String, it: String, ja: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(tr(es, en, fr, de, it, ja), appLocale())

private val japanese: Boolean get() = com.wakeagenda.app.i18n.LanguageManager.currentOrDefault() == com.wakeagenda.app.i18n.AppLanguage.JA

/** Quita el punto de las abreviaturas de mes («nov.» → «nov»), no el de «16.» en alemán. */
private fun String.withoutAbbreviationDots(): String = replace(Regex("(\\p{L})\\."), "$1")

private fun LocalDate.shortDayMonth(withYear: Boolean): String {
    val f = if (withYear) pattern("d MMM yyyy", "d MMM yyyy", "d MMM yyyy", "d. MMM yyyy", "d MMM yyyy", "yyyy年M月d日")
    else pattern("d MMM", "d MMM", "d MMM", "d. MMM", "d MMM", "M月d日")
    return format(f).withoutAbbreviationDots()
}

/** «16 – 22 nov», «30 nov – 6 dic», «16 nov 2026 – 28 feb 2027». */
internal fun weekLabel(start: LocalDate, end: LocalDate): String = when {
    start.year != end.year -> "${start.shortDayMonth(true)} – ${end.shortDayMonth(true)}"
    start.month == end.month && !japanese -> "${start.dayOfMonth}${if (tr("", "", "", ".", "", "") == ".") "." else ""} – ${end.shortDayMonth(false)}"
    else -> "${start.shortDayMonth(false)} – ${end.shortDayMonth(false)}"
}

/** Cabecera ilustrada del mes, con un paisaje de su estación. */
@Composable
internal fun MonthBanner(month: YearMonth) {
    val style = seasonOf(month).style()
    val name = month.atDay(1).format(pattern("LLLL", "LLLL", "LLLL", "LLLL", "LLLL", "M月"))
        .replaceFirstChar { it.titlecase(appLocale()) }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .height(76.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(style.background)
            .semantics { contentDescription = "$name ${month.year}" },
    ) {
        Image(
            painterResource(style.image),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.matchParentSize(),
        )
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
            Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = style.ink)
            Spacer(Modifier.width(8.dp))
            Text(month.year.toString(), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = style.inkSoft)
        }
    }
}

@Composable
internal fun WeekLabel(start: LocalDate, end: LocalDate) {
    Text(
        weekLabel(start, end),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 54.dp, top = 6.dp, bottom = 2.dp),
    )
}

/** Un día: la fecha a la izquierda y sus eventos a la derecha (con la línea de «ahora» si es hoy). */
@Composable
internal fun ScheduleDay(
    date: LocalDate,
    events: List<Event>,
    nowIndex: Int?,
    isToday: Boolean,
    marked: Set<Long>,
    selecting: Boolean,
    onOpen: (Event) -> Unit,
    onToggle: (Event) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DateColumn(date, isToday)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            events.forEachIndexed { index, event ->
                if (nowIndex == index) NowLine()
                ScheduleCard(event, event.id in marked, selecting, onOpen = { onOpen(event) }, onToggle = { onToggle(event) })
            }
            if (nowIndex != null && nowIndex >= events.size) NowLine()
        }
    }
}

@Composable
private fun DateColumn(date: LocalDate, isToday: Boolean) {
    val weekday = date.format(pattern("EEE", "EEE", "EEE", "EEE", "EEE", "E")).withoutAbbreviationDots().lowercase(appLocale())
    Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isToday) {
            Box(Modifier.padding(top = 2.dp).size(40.dp).clip(CircleShape).background(OrangeDeep), contentAlignment = Alignment.Center) {
                Text(date.dayOfMonth.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        } else {
            Box(Modifier.padding(top = 2.dp).height(40.dp), contentAlignment = Alignment.Center) {
                Text(date.dayOfMonth.toString(), fontSize = 22.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Línea de «ahora»: separa lo que ya ha empezado de lo que viene. */
@Composable
private fun NowLine() {
    val color = OrangeDeep
    Box(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .semantics { contentDescription = tr("Ahora", "Now", "Maintenant", "Jetzt", "Adesso", "現在") },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(color))
        Box(Modifier.offset(x = (-5).dp).size(10.dp).clip(CircleShape).background(color))
    }
}

/** Tarjeta de un evento, con el dibujo de su tema a la derecha (según su título o, si no, su categoría). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScheduleCard(event: Event, isMarked: Boolean, selecting: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val art = EventArtPicker.pick(event.title, event.category).style()
    val fill = art.background
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (selecting) SelectionMark(isMarked)
        Box(
            Modifier
                .weight(1f)
                .clip(shape)
                .background(fill)
                .then(if (isMarked) Modifier.border(3.dp, Orange, shape) else Modifier)
                .combinedClickable(
                    onClick = { if (selecting) onToggle() else onOpen() },
                    onLongClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onToggle()
                    },
                ),
        ) {
            // El dibujo ocupa la derecha y se funde con el fondo hacia el texto, que queda siempre legible.
            Box(Modifier.matchParentSize()) {
                Image(
                    painterResource(art.image),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.CenterEnd,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.66f),
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(
                            0f to fill, 0.34f to fill, 0.48f to fill.copy(alpha = 0.7f), 0.66f to fill.copy(alpha = 0f), 1f to fill.copy(alpha = 0f),
                        ),
                    ),
                )
            }
            Column(
                Modifier
                    .fillMaxWidth(0.70f)
                    .heightIn(min = 96.dp)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    event.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ArtInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(event.timeRange(), style = MaterialTheme.typography.bodyMedium, color = ArtInkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (event.repeat != EventRepeat.NONE) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = tr("Se repite", "Repeats", "Se répète", "Wiederholt sich", "Si ripete", "繰り返し"),
                            tint = ArtInkSoft,
                            modifier = Modifier.padding(start = 6.dp).size(16.dp),
                        )
                    }
                }
                if (event.location.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Place, contentDescription = null, tint = ArtInkSoft, modifier = Modifier.size(15.dp))
                        Text(
                            event.location,
                            style = MaterialTheme.typography.bodySmall,
                            color = ArtInkSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fondo discreto con el dibujo del evento para su ficha (detalle del día): arriba a la derecha, suave y fundido hacia
 * la izquierda y hacia abajo, para que no estorbe al texto. Va detrás del contenido, con `Modifier.matchParentSize()`.
 */
@Composable
internal fun EventArtBackdrop(event: Event, modifier: Modifier = Modifier) {
    val strength = if (com.wakeagenda.app.ui.theme.LocalDarkTheme.current) 0.22f else 0.38f
    Box(modifier) {
        Image(
            painterResource(event.artImage()),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.8f)
                .height(150.dp)
                .graphicsLayer { alpha = strength; compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Se desvanece hacia la izquierda y hacia abajo (sin bordes duros sobre el fondo de la tarjeta).
                    drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color.Black), blendMode = BlendMode.DstIn)
                    drawRect(Brush.verticalGradient(0.55f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        )
    }
}
