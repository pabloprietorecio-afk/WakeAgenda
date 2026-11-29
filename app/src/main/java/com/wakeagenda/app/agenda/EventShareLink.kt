package com.wakeagenda.app.agenda

import com.wakeagenda.app.calendar.CalendarExport
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.endTimeMillis
import java.nio.charset.StandardCharsets
import java.time.ZoneId
import java.util.Base64
import org.json.JSONObject

/**
 * Enlace para compartir un evento con quien sea (WhatsApp, correo…), sin servidor ni cuentas:
 * `https://pabloprietorecio-afk.github.io/e/#<datos>`.
 *
 * - Los datos del evento van en el propio enlace (JSON en base64url) y detrás de `#`, que el navegador nunca manda al
 *   servidor: GitHub no ve de qué va el evento.
 * - Con WakeAgenda instalada, Android abre el enlace en la app («Añadir a mi agenda»). Sin ella, la página muestra el
 *   evento, ofrece añadirlo a cualquier calendario (.ics) y el botón de Google Play.
 * - Lleva un identificador fijo del evento ([Shared.uid]): si se cambia y se vuelve a compartir, quien ya lo tenía
 *   recibe una actualización de su copia en vez de un duplicado (ver SharedEventIds).
 *
 * Lógica pura (sin Android), probada en EventShareLinkTest. La página web decodifica el mismo formato.
 */
object EventShareLink {
    const val HOST = "pabloprietorecio-afk.github.io"
    const val PATH = "/e/"
    /** Parámetro con los datos cuando el enlace llega como `?d=` (el botón «Abrir en WakeAgenda» de la página). */
    const val QUERY = "d"
    private const val VERSION = 1
    /** La descripción se recorta para que el enlace no sea enorme (WhatsApp y el correo aguantan, pero no hace falta más). */
    const val MAX_DESCRIPTION = 1500
    private const val MAX_TITLE = 200
    private const val MAX_LOCATION = 300

    data class Shared(
        val title: String,
        val startMillis: Long,
        val endMillis: Long,
        val allDay: Boolean = false,
        val description: String = "",
        val location: String = "",
        /** Regla de repetición (RFC 5545), null = no se repite. */
        val rrule: String? = null,
        val category: EventCategory = EventCategory.PERSONAL,
        val timeZone: String? = null,
        /** Identificador fijo del evento compartido (para las actualizaciones); null en enlaces sin él. */
        val uid: String? = null,
    )

    private val UID = Regex("^[A-Za-z0-9]{8,40}$")

    /** Lo que se comparte de un evento: de una serie, la serie entera desde su primera fecha. */
    fun fromEvent(event: Event, zone: ZoneId = ZoneId.systemDefault(), uid: String? = null): Shared {
        val series = event.repeat != EventRepeat.NONE && event.seriesStartMillis > 0
        val start = if (series) event.seriesStartMillis else event.startMillis
        val end = start + (event.endTimeMillis - event.startMillis).coerceAtLeast(0L)
        return Shared(
            title = event.title.trim().take(MAX_TITLE),
            startMillis = start,
            endMillis = end,
            allDay = event.allDay,
            description = event.description.trim().take(MAX_DESCRIPTION),
            location = event.location.trim().take(MAX_LOCATION),
            rrule = CalendarExport.rrule(event.repeat, event.repeatEvery, event.repeatUntilEpochDay, zone, event.allDay),
            category = event.category,
            timeZone = event.timeZone,
            uid = uid?.takeIf { UID.matches(it) },
        )
    }

    fun url(shared: Shared): String = "https://$HOST$PATH#" + encode(shared)

    fun encode(shared: Shared): String {
        val o = JSONObject()
            .put("v", VERSION)
            .put("t", shared.title)
            .put("s", shared.startMillis)
            .put("e", shared.endMillis)
            .put("c", shared.category.name)
        if (shared.allDay) o.put("a", 1)
        if (shared.description.isNotBlank()) o.put("d", shared.description)
        if (shared.location.isNotBlank()) o.put("l", shared.location)
        shared.rrule?.let { o.put("r", it) }
        shared.timeZone?.let { o.put("z", it) }
        shared.uid?.let { o.put("u", it) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(o.toString().toByteArray(StandardCharsets.UTF_8))
    }

    /** null si los datos no son un evento válido (enlace cortado, manipulado o de una versión futura). */
    fun decode(payload: String?): Shared? = runCatching {
        val clean = payload?.trim()?.trimStart('#')?.takeIf { it.isNotEmpty() } ?: return null
        val json = String(Base64.getUrlDecoder().decode(clean.replace('+', '-').replace('/', '_').trimEnd('=')), StandardCharsets.UTF_8)
        val o = JSONObject(json)
        if (o.optInt("v", 0) !in 1..VERSION) return null
        val title = o.optString("t").trim().take(MAX_TITLE)
        val start = o.optLong("s", 0L)
        if (title.isEmpty() || start <= 0L) return null
        val end = o.optLong("e", 0L).takeIf { it >= start } ?: start
        Shared(
            title = title,
            startMillis = start,
            endMillis = end,
            allDay = o.optInt("a", 0) == 1,
            description = o.optString("d").take(MAX_DESCRIPTION),
            location = o.optString("l").take(MAX_LOCATION),
            rrule = o.optString("r").takeIf { it.startsWith("FREQ=") && it.length < 200 },
            category = runCatching { EventCategory.valueOf(o.optString("c")) }.getOrDefault(EventCategory.PERSONAL),
            timeZone = o.optString("z").takeIf { it.isNotBlank() && runCatching { ZoneId.of(it) }.isSuccess },
            uid = o.optString("u").takeIf { UID.matches(it) },
        )
    }.getOrNull()

    /** Si el enlace es de un evento compartido, sus datos (del `#` o del parámetro `d`); si no, null. */
    fun payloadOf(scheme: String?, host: String?, path: String?, fragment: String?, queryD: String?): String? {
        if (!scheme.equals("https", ignoreCase = true) || !host.equals(HOST, ignoreCase = true)) return null
        if (path == null || !(path == "/e" || path.startsWith("/e/"))) return null
        return fragment?.takeIf { it.isNotBlank() } ?: queryD?.takeIf { it.isNotBlank() }
    }
}
