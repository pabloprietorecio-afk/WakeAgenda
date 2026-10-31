package com.wakeagenda.app.agenda

import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import com.wakeagenda.app.calendar.ExternalEventDraft
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import java.time.LocalDate
import java.time.LocalTime

/**
 * Argumentos con los que [ExternalEventActivity] abre el formulario de evento: los mismos que usa la navegación
 * («id», «date», «occ») más el borrador ya revisado de la otra app. Viajan en el [SavedStateHandle] del formulario,
 * así que sobreviven a girar la pantalla y a que Android cierre la app en segundo plano.
 */
object ExternalEventArgs {
    private const val MARKER = "ext"
    private const val TITLE = "ext_title"
    private const val DESCRIPTION = "ext_description"
    private const val LOCATION = "ext_location"
    private const val DATE = "ext_date"
    private const val START = "ext_start"
    private const val END = "ext_end"
    private const val ALL_DAY = "ext_all_day"
    private const val CATEGORY = "ext_category"
    private const val REPEAT = "ext_repeat"
    private const val EVERY = "ext_every"
    private const val UNTIL = "ext_until"
    private const val REPEAT_DROPPED = "ext_repeat_dropped"
    private const val ATTENDEES = "ext_attendees"

    /** [eventId] -1 = evento nuevo; si no, el de WakeAgenda que corresponde al que la otra app quiere editar. */
    fun bundle(eventId: Long, occurrenceEpochDay: Long, draft: ExternalEventDraft): Bundle = Bundle().apply {
        putLong("id", eventId)
        putLong("date", -1L)
        putLong("occ", occurrenceEpochDay)
        putBoolean(MARKER, true)
        putString(TITLE, draft.title)
        putString(DESCRIPTION, draft.description)
        putString(LOCATION, draft.location)
        putLong(DATE, draft.date?.toEpochDay() ?: -1L)
        putInt(START, draft.start?.toSecondOfDay()?.div(60) ?: -1)
        putInt(END, draft.end?.toSecondOfDay()?.div(60) ?: -1)
        putBoolean(ALL_DAY, draft.allDay)
        putString(CATEGORY, draft.category.name)
        putString(REPEAT, draft.repeat.name)
        putInt(EVERY, draft.repeatEvery)
        putLong(UNTIL, draft.repeatUntil?.toEpochDay() ?: -1L)
        putBoolean(REPEAT_DROPPED, draft.repeatDropped)
        putStringArrayList(ATTENDEES, ArrayList(draft.attendees))
    }

    fun isArgs(bundle: Bundle?): Boolean = runCatching { bundle?.getBoolean(MARKER, false) == true }.getOrDefault(false)

    fun read(bundle: Bundle): ExternalEventDraft? {
        if (!isArgs(bundle)) return null
        return draftOf(
            get = { key ->
                @Suppress("DEPRECATION")
                bundle.get(key)
            },
        )
    }

    fun read(handle: SavedStateHandle): ExternalEventDraft? {
        if (handle.get<Boolean>(MARKER) != true) return null
        return draftOf(get = { handle.get<Any>(it) })
    }

    private fun draftOf(get: (String) -> Any?): ExternalEventDraft {
        fun long(key: String) = (get(key) as? Long)?.takeIf { it >= 0 }
        fun int(key: String) = (get(key) as? Int)?.takeIf { it >= 0 }
        fun minuteOfDay(key: String) = int(key)?.takeIf { it < 24 * 60 }?.let { LocalTime.of(it / 60, it % 60) }
        return ExternalEventDraft(
            title = get(TITLE) as? String ?: "",
            description = get(DESCRIPTION) as? String ?: "",
            location = get(LOCATION) as? String ?: "",
            date = long(DATE)?.let(LocalDate::ofEpochDay),
            start = minuteOfDay(START),
            end = minuteOfDay(END),
            allDay = get(ALL_DAY) as? Boolean ?: false,
            category = (get(CATEGORY) as? String)?.let { runCatching { EventCategory.valueOf(it) }.getOrNull() }
                ?: EventCategory.PERSONAL,
            repeat = (get(REPEAT) as? String)?.let { runCatching { EventRepeat.valueOf(it) }.getOrNull() }
                ?: EventRepeat.NONE,
            repeatEvery = int(EVERY)?.coerceAtLeast(1) ?: 1,
            repeatUntil = long(UNTIL)?.let(LocalDate::ofEpochDay),
            repeatDropped = get(REPEAT_DROPPED) as? Boolean ?: false,
            attendees = (get(ATTENDEES) as? List<*>)?.filterIsInstance<String>().orEmpty(),
        )
    }
}
