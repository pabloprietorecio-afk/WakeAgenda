package com.wakeagenda.app.ui.agenda

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.calendar.AirportZones
import com.wakeagenda.app.calendar.CalendarImport
import com.wakeagenda.app.calendar.FlightInfo
import com.wakeagenda.app.calendar.Flights
import com.wakeagenda.app.calendar.GmailEvents
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventTime
import com.wakeagenda.app.domain.model.durationMillis
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import java.time.Instant
import java.time.ZoneId

/**
 * En lugar del texto automático de Google («Para ver información detallada… utiliza la aplicación oficial…»), una
 * tarjeta clara: el evento lo creó Google desde un correo de Gmail y los detalles de la reserva se ven en Google
 * Calendar. Toda la tarjeta y el botón grande abren ese mismo evento allí; el segundo botón, el correo original.
 */
@Composable
fun GmailEventCard(event: Event, accent: Color) {
    val context = LocalContext.current
    val mailUrl = GmailEvents.gmailUrl(event.description)
    Flights.parse(event.title, event.location)?.let { FlightSummary(event, it, accent) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = 0.10f))
            .clickable(role = Role.Button) { GoogleCalendarLink.open(context, event) }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MarkEmailRead, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    tr(
                        "Creado por Google desde Gmail",
                        "Created by Google from Gmail",
                        "Créé par Google depuis Gmail",
                        "Von Google aus Gmail erstellt",
                        "Creato da Google da Gmail",
                        "Gmail をもとに Google が作成",
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    tr(
                        "Los detalles de la reserva (compañía, terminal, confirmación…) solo se ven en Google Calendar.",
                        "Booking details (company, terminal, confirmation…) are only shown in Google Calendar.",
                        "Les détails de la réservation (compagnie, terminal, confirmation…) ne s’affichent que dans Google Agenda.",
                        "Die Buchungsdetails (Gesellschaft, Terminal, Bestätigung …) zeigt nur Google Kalender.",
                        "I dettagli della prenotazione (compagnia, terminal, conferma…) si vedono solo in Google Calendar.",
                        "予約の詳細（会社、ターミナル、予約番号など）は Google カレンダーにのみ表示されます。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        BigButton(
            text = tr("Ver en Google Calendar", "Open in Google Calendar", "Ouvrir dans Google Agenda", "In Google Kalender öffnen", "Apri in Google Calendar", "Google カレンダーで開く"),
            onClick = { GoogleCalendarLink.open(context, event) },
            icon = Icons.Rounded.CalendarMonth,
            style = ButtonStyle.Blue,
            compact = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (mailUrl != null) {
            BigButton(
                text = tr("Ver el correo original", "Open the original email", "Voir l’e-mail d’origine", "Original-E-Mail öffnen", "Apri l’email originale", "元のメールを開く"),
                onClick = { GoogleCalendarLink.openUrl(context, mailUrl) },
                icon = Icons.Rounded.Email,
                style = ButtonStyle.Soft,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Abre un evento en Google Calendar (o, si no está, en la app de calendario del móvil o en la web). */
object GoogleCalendarLink {
    private const val GOOGLE_CALENDAR = "com.google.android.calendar"

    fun open(context: Context, event: Event) {
        val begin = event.startMillis
        val end = begin + event.durationMillis
        val deviceId = CalendarImport.deviceEventIdOf(event.externalId)
        // El mismo evento del calendario del móvil (intent documentado de CalendarContract) o, si no se sabe cuál, ese día.
        val view = if (deviceId != null) {
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, deviceId))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        } else {
            Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(begin.toString()).build())
        }
        val day = Instant.ofEpochMilli(begin).atZone(ZoneId.systemDefault()).toLocalDate()
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://calendar.google.com/calendar/r/day/${day.year}/${day.monthValue}/${day.dayOfMonth}"),
        )
        start(context, listOf(Intent(view).setPackage(GOOGLE_CALENDAR), view, web))
    }

    fun openUrl(context: Context, url: String) {
        start(context, listOf(Intent(Intent.ACTION_VIEW, Uri.parse(url))))
    }

    private fun start(context: Context, attempts: List<Intent>) {
        for (intent in attempts) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // Se prueba la siguiente forma.
            } catch (e: SecurityException) {
                // Idem.
            }
        }
    }
}

/**
 * Resumen de un vuelo creado desde Gmail con lo que sí llega al móvil: compañía y número, origen → destino, salida,
 * llegada y duración. Como en la tarjeta de embarque, la salida va en la hora del aeropuerto de origen y la llegada en
 * la del destino («Sale 16:20 (Canarias) · llega 20:05 (Madrid)»). Google guarda estos eventos con la zona del
 * calendario, así que la de cada aeropuerto se saca de su código o su ciudad ([AirportZones]); si no se sabe, la del
 * fin o del inicio del evento y, en último caso, la del móvil.
 */
@Composable
private fun FlightSummary(event: Event, flight: FlightInfo, accent: Color) {
    val device = ZoneId.systemDefault()
    val eventZone = event.timeZone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
    val eventEndZone = event.endTimeZone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
    val departureZone = AirportZones.zoneFor(flight.originCode, flight.originCity) ?: eventZone ?: device
    // La zona de fin del evento, si Google la guardó, es la del aeropuerto de llegada; si no, por el nombre del destino.
    val arrivalZone = eventEndZone ?: AirportZones.zoneFor(null, flight.destination) ?: departureZone
    val start = Instant.ofEpochMilli(event.startMillis).atZone(departureZone)
    val end = Instant.ofEpochMilli(event.startMillis + event.durationMillis).atZone(arrivalZone)
    val minutes = ((event.durationMillis + 30_000) / 60_000).toInt()
    val hm = { t: java.time.ZonedDateTime -> "%02d:%02d".format(t.hour, t.minute) }
    val place = { zone: ZoneId -> " (" + EventTime.zoneLabel(zone) + ")" }
    val nextDay = end.toLocalDate().isAfter(start.toLocalDate())
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Flight, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
            Text(
                listOfNotNull(flight.airline, flight.flightNumber).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        val origin = when {
            flight.originCity != null && flight.originCode != null -> "${flight.originCity} (${flight.originCode})"
            else -> flight.originCity ?: flight.originCode
        }
        if (origin != null || flight.destination != null) {
            Text(
                "${origin ?: "…"}  →  ${flight.destination ?: "…"}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            tr("Sale ", "Departs ", "Départ ", "Abflug ", "Partenza ", "出発 ") + hm(start) + place(departureZone),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            tr("Llega ", "Arrives ", "Arrivée ", "Ankunft ", "Arrivo ", "到着 ") + hm(end) +
                (if (nextDay) tr(" (+1 día)", " (+1 day)", " (+1 jour)", " (+1 Tag)", " (+1 giorno)", "（翌日）") else "") +
                place(arrivalZone),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            tr("Duración: ", "Duration: ", "Durée : ", "Dauer: ", "Durata: ", "所要時間：") + durationLabel(minutes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** «2 h 55 min», «45 min», «3 h». */
private fun durationLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}
