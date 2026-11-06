package com.wakeagenda.app.domain.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * En qué hora local se enseña un evento. Por defecto, la del móvil; si el evento tiene otra zona en su calendario
 * original (un vuelo que sale de Tenerife), la suya, con el lugar entre paréntesis: «16:20 (Canarias)». Los avisos no
 * cambian: siguen sonando en el instante del evento.
 */
object EventTime {
    private val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * La zona del evento cuando su hora local no coincide con la del móvil en ese momento; null si es la misma (aunque
     * se llame distinto, como París y Madrid), no consta o es de «todo el día».
     */
    fun foreignZone(timeZone: String?, atMillis: Long, device: ZoneId = ZoneId.systemDefault()): ZoneId? {
        val id = timeZone?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val zone = runCatching { ZoneId.of(id) }.getOrNull() ?: return null
        val instant = Instant.ofEpochMilli(atMillis)
        return zone.takeIf { it.rules.getOffset(instant) != device.rules.getOffset(instant) }
    }

    fun foreignZone(event: Event, device: ZoneId = ZoneId.systemDefault()): ZoneId? =
        if (event.allDay) null else foreignZone(event.timeZone, event.startMillis, device)

    /** La zona en la que se muestran las horas del evento: la suya si es otra, o la del móvil. */
    fun displayZone(event: Event, device: ZoneId = ZoneId.systemDefault()): ZoneId = foreignZone(event, device) ?: device

    /** «16:20» del instante [millis] en [zone]. */
    fun hm(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().format(HM)

    /** « (Canarias)» si el evento va en otra zona; vacío si no. */
    fun suffix(event: Event, device: ZoneId = ZoneId.systemDefault(), label: (ZoneId) -> String = ::zoneLabel): String =
        foreignZone(event, device)?.let { " (${label(it)})" } ?: ""

    /** Hora de inicio para mostrar: «16:20 (Canarias)» o, en la zona del móvil, «17:20». */
    fun start(event: Event, device: ZoneId = ZoneId.systemDefault(), label: (ZoneId) -> String = ::zoneLabel): String =
        hm(event.startMillis, displayZone(event, device)) + suffix(event, device, label)

    /**
     * La misma hora de inicio en la zona del móvil, con su lugar, para cuando el evento va en otra zona: «17:20» y
     * «Madrid» (el texto lo compone quien lo muestra). Null si el evento va en la zona del móvil.
     */
    fun deviceEquivalent(
        event: Event,
        device: ZoneId = ZoneId.systemDefault(),
        label: (ZoneId) -> String = ::zoneLabel,
    ): Pair<String, String>? {
        foreignZone(event, device) ?: return null
        return hm(event.startMillis, device) to label(device)
    }

    /**
     * Nombre corto del lugar de una zona en el idioma de la app («Canarias», «Madrid», «Nueva York»), según los datos de
     * zonas de Android; si no hay, la ciudad del identificador («Atlantic/Canary» → «Canary»).
     */
    fun zoneLabel(zone: ZoneId): String {
        val locale = runCatching { com.wakeagenda.app.i18n.appLocale() }.getOrDefault(Locale.getDefault())
        val name = runCatching {
            android.icu.text.TimeZoneNames.getInstance(android.icu.util.ULocale.forLocale(locale))
                .getExemplarLocationName(zone.id)
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: fallbackLabel(zone)
    }

    /** «Atlantic/Canary» → «Canary», «America/New_York» → «New York»; un desfase fijo («+01:00») tal cual. */
    fun fallbackLabel(zone: ZoneId): String = zone.id.substringAfterLast('/').replace('_', ' ')
}
