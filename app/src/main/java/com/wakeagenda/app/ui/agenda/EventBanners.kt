package com.wakeagenda.app.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.domain.model.BannerSegment
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.dayCount
import com.wakeagenda.app.domain.model.endTimeMillis
import com.wakeagenda.app.domain.model.isMultiDay
import com.wakeagenda.app.domain.model.lastDate
import com.wakeagenda.app.domain.model.startDate
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.accentColor
import com.wakeagenda.app.ui.components.onAccent
import com.wakeagenda.app.ui.util.longLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hm = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Carriles de franjas de una semana: cada evento de varios días (o de todo el día) es UNA sola barra que cruza sus
 * días sin huecos. Extremo redondeado donde empieza y donde acaba; recto si sigue en la semana anterior o siguiente.
 * Si hay más carriles de los que caben, se indica cuántos faltan en [hiddenLabel].
 */
@Composable
internal fun BannerLanesView(
    lanes: List<List<BannerSegment>>,
    maxLanes: Int,
    barHeight: Dp,
    onOpen: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lanes.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        lanes.take(maxLanes).forEach { lane ->
            Row(Modifier.fillMaxWidth().height(barHeight + 2.dp).padding(vertical = 1.dp)) {
                var col = 0
                lane.forEach { seg ->
                    if (seg.startCol > col) Spacer(Modifier.weight((seg.startCol - col).toFloat()))
                    BannerBar(seg, onOpen, Modifier.weight(seg.span.toFloat()).fillMaxHeight())
                    col = seg.endCol + 1
                }
                if (col < 7) Spacer(Modifier.weight((7 - col).toFloat()))
            }
        }
        val hidden = lanes.drop(maxLanes).sumOf { it.size }
        if (hidden > 0) {
            Text(
                tr("+$hidden más", "+$hidden more", "+$hidden de plus", "+$hidden weitere", "+$hidden altri", "ほか ${hidden} 件"),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 1.dp),
            )
        }
    }
}

@Composable
private fun BannerBar(seg: BannerSegment, onOpen: (Event) -> Unit, modifier: Modifier) {
    val accent = seg.event.accentColor()
    val radius = 8.dp
    val shape = RoundedCornerShape(
        topStart = if (seg.startsHere) radius else 0.dp,
        bottomStart = if (seg.startsHere) radius else 0.dp,
        topEnd = if (seg.endsHere) radius else 0.dp,
        bottomEnd = if (seg.endsHere) radius else 0.dp,
    )
    val label = seg.event.title
    Box(
        modifier
            // Solo se separa del borde de la casilla en sus extremos reales: en medio la barra es continua.
            .padding(start = if (seg.startsHere) 2.dp else 0.dp, end = if (seg.endsHere) 2.dp else 0.dp)
            .clip(shape)
            .background(accent)
            .clickable(role = Role.Button) { onOpen(seg.event) }
            .semantics { contentDescription = label + ", " + whenLabel(seg.event) }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            (if (seg.startsHere) "" else "‹ ") + label,
            fontSize = 11.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = onAccent(accent),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Cuándo es un evento, en una línea: «mié 4 nov · 17:00 – 18:00», «sáb 7 nov · Todo el día»,
 * «dom 1 ago 15:00 → mar 10 ago 12:00», «sáb 7 nov → dom 8 nov · 2 días».
 */
internal fun whenLabel(event: Event, zone: ZoneId = ZoneId.systemDefault()): String {
    // Si el evento va en otra zona (un vuelo desde Tenerife), sus fechas y horas son las de allí y se dice dónde:
    // «dom 8 nov · 16:20 – 18:55 (Canarias)».
    val shown = com.wakeagenda.app.domain.model.EventTime.displayZone(event, zone)
    val suffix = com.wakeagenda.app.domain.model.EventTime.suffix(event, zone)
    val first = event.startDate(shown)
    val last = event.lastDate(shown)
    val start = Instant.ofEpochMilli(event.startMillis).atZone(shown).toLocalTime()
    val end = Instant.ofEpochMilli(event.endTimeMillis).atZone(shown).toLocalTime()
    return when {
        event.allDay && last == first -> "${first.longLabel()} · " + tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno", "終日")
        event.allDay -> {
            val n = event.dayCount(zone)
            "${first.longLabel()} → ${last.longLabel()} · " + tr("$n días", "$n days", "$n jours", "$n Tage", "$n giorni", "${n} 日間")
        }
        event.isMultiDay(zone) -> "${first.longLabel()} ${start.format(hm)} → ${last.longLabel()} ${end.format(hm)}$suffix"
        else -> "${first.longLabel()} · ${start.format(hm)} – ${end.format(hm)}$suffix"
    }
}

/** Dos líneas cortas para la columna de hora de la línea de tiempo, según el día [day] que se está viendo. */
internal fun timelineLabels(event: Event, day: LocalDate?, zone: ZoneId = ZoneId.systemDefault()): Pair<String, String> {
    // Las horas, en la del evento si va en otra zona (dónde, se dice en la línea de debajo del título).
    val timeZone = com.wakeagenda.app.domain.model.EventTime.displayZone(event, zone)
    val start = Instant.ofEpochMilli(event.startMillis).atZone(timeZone).toLocalTime().format(hm)
    val end = Instant.ofEpochMilli(event.endTimeMillis).atZone(timeZone).toLocalTime().format(hm)
    val first = event.startDate(zone)
    val total = event.dayCount(zone)
    if (total <= 1) {
        return if (event.allDay) tr("Todo", "All", "Toute", "Ganz", "Tutto", "すべて") to tr("el día", "day", "la journée", "tägig", "il giorno", "日目")
        else start to end
    }
    val shown = day ?: first
    val k = (java.time.temporal.ChronoUnit.DAYS.between(first, shown) + 1).coerceIn(1, total.toLong())
    val counter = tr("$k de $total", "$k of $total", "$k sur $total", "$k von $total", "$k di $total", "${k} / ${total}")
    return when {
        event.allDay -> tr("Día $k", "Day $k", "Jour $k", "Tag $k", "Giorno $k", "${k} 日目") to tr("de $total", "of $total", "sur $total", "von $total", "di $total", "（全 ${total} 日）")
        k == 1L -> start to counter
        k == total.toLong() -> "→ $end" to counter
        else -> tr("Día $k", "Day $k", "Jour $k", "Tag $k", "Giorno $k", "${k} 日目") to tr("de $total", "of $total", "sur $total", "von $total", "di $total", "（全 ${total} 日）")
    }
}
