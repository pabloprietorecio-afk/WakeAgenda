package com.wakeagenda.app.assistant

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wakeagenda.app.MainActivity
import com.wakeagenda.app.R
import com.wakeagenda.app.agenda.EXTRA_EVENT_ID
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.alarm.TimerManager
import com.wakeagenda.app.calendar.DeviceCalendarSource
import com.wakeagenda.app.calendar.DeviceCalendarWriter
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRange
import com.wakeagenda.app.domain.model.EventStorage
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.domain.usecase.DeleteAlarmUseCase
import com.wakeagenda.app.domain.usecase.DeleteEventUseCase
import com.wakeagenda.app.domain.usecase.SaveAlarmUseCase
import com.wakeagenda.app.domain.usecase.SaveEventUseCase
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.widget.WakeWidgets
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Resultado de ejecutar una acción; [undo] la deshace. */
class ExecResult(val ok: Boolean, val summary: String, val undo: (suspend () -> Unit)? = null)

/**
 * Ejecuta lo que el asistente propuso y el usuario aceptó, con los mismos casos de uso que el resto de la app (así las
 * alarmas se programan, los eventos avisan y se copian a los calendarios del móvil como si se hubieran creado a mano).
 */
@Singleton
class AssistantExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saveAlarm: SaveAlarmUseCase,
    private val deleteAlarm: DeleteAlarmUseCase,
    private val saveEvent: SaveEventUseCase,
    private val deleteEvent: DeleteEventUseCase,
    private val timers: TimerManager,
    private val watches: WatchStore,
    private val calendarSource: DeviceCalendarSource,
    private val calendarWriter: DeviceCalendarWriter,
    private val userPrefs: UserPrefs,
) {

    suspend fun execute(action: AssistantAction): ExecResult = when (action) {
        is AssistantAction.CreateAlarm -> createAlarm(action)
        is AssistantAction.CreateEvent -> createEvent(action)
        is AssistantAction.CreateReminder -> createReminder(action)
        is AssistantAction.WatchDate -> createWatch(action)
    }

    private suspend fun createAlarm(a: AssistantAction.CreateAlarm): ExecResult {
        val mode = when (a.repeat) {
            AssistantRepeat.ONCE -> RepeatMode.ONCE
            AssistantRepeat.DAILY -> RepeatMode.DAILY
            AssistantRepeat.WEEKDAYS -> RepeatMode.WEEKDAYS
            AssistantRepeat.WEEKENDS -> RepeatMode.WEEKENDS
            AssistantRepeat.CUSTOM -> RepeatMode.CUSTOM
        }
        val alarm = Alarm(
            hour = a.hour,
            minute = a.minute,
            label = a.label,
            repeatMode = mode,
            customDaysMask = a.daysMask,
            dateEpochDay = a.date?.toEpochDay(),
        )
        val id = saveAlarm(alarm)
        WakeWidgets.refreshAll(context)
        return ExecResult(
            ok = true,
            summary = tr("Alarma guardada", "Alarm saved", "Alarme enregistrée", "Wecker gespeichert", "Sveglia salvata", "アラームを保存しました"),
            undo = {
                deleteAlarm(id)
                WakeWidgets.refreshAll(context)
            },
        )
    }

    private suspend fun createEvent(a: AssistantAction.CreateEvent): ExecResult {
        val zone = ZoneId.systemDefault()
        val range = timeRange(a)
        val event = Event(
            title = a.title,
            startMillis = EventStorage.startMillis(range, zone),
            endMillis = EventStorage.endMillis(range, zone),
            allDay = range.allDay,
            location = a.location,
            category = EventCategory.entries.firstOrNull { it.name == a.category.name } ?: EventCategory.PERSONAL,
            reminders = a.remindBeforeMinutes,
        )
        val id = saveEvent(event, calendarIdsForNewEvent())
        WakeWidgets.refreshAll(context)
        return ExecResult(
            ok = true,
            summary = tr("Evento guardado en la agenda", "Event saved to your calendar", "Événement enregistré dans l’agenda", "Termin im Kalender gespeichert", "Evento salvato in agenda", "予定を保存しました"),
            undo = {
                runCatching { deleteEvent(id) }
                WakeWidgets.refreshAll(context)
            },
        )
    }

    private fun timeRange(a: AssistantAction.CreateEvent): EventRange {
        val time = a.time
        if (time == null) {
            // De todo el día: solo cuenta la fecha (el rango guarda el último día incluido).
            val day = a.date.atStartOfDay()
            return EventRange(day, day, allDay = true)
        }
        val start = a.date.atTime(time)
        return EventRange(start, start.plusMinutes(a.durationMinutes.toLong()))
    }

    private fun createReminder(a: AssistantAction.CreateReminder): ExecResult {
        val at = a.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val id = timers.startAt(at, a.text)
        WakeWidgets.refreshAll(context)
        return ExecResult(
            ok = true,
            summary = tr("Aviso programado", "Reminder set", "Rappel programmé", "Erinnerung gesetzt", "Promemoria impostato", "リマインダーを設定しました"),
            undo = {
                timers.remove(id)
                WakeWidgets.refreshAll(context)
            },
        )
    }

    private fun createWatch(a: AssistantAction.WatchDate): ExecResult {
        val now = System.currentTimeMillis()
        val watch = Watch(
            id = now,
            topic = a.topic,
            eventTitle = a.eventTitle,
            remindBeforeDays = a.remindBeforeDays,
            createdAt = now,
            // La IA acaba de buscar y no había fecha: la primera comprobación será dentro de una semana.
            lastCheckedAt = now,
            lastNote = "",
        )
        if (!watches.add(watch)) {
            return ExecResult(
                ok = false,
                summary = tr(
                    "Ya vigilas ${WatchStore.MAX_WATCHES} fechas. Quita alguna antes de añadir otra.",
                    "You’re already watching ${WatchStore.MAX_WATCHES} dates. Remove one before adding another.",
                    "Tu surveilles déjà ${WatchStore.MAX_WATCHES} dates. Retires-en une avant d’en ajouter.",
                    "Du beobachtest schon ${WatchStore.MAX_WATCHES} Termine. Entferne einen, bevor du einen neuen hinzufügst.",
                    "Stai già seguendo ${WatchStore.MAX_WATCHES} date. Rimuovine una prima di aggiungerne un’altra.",
                    "すでに ${WatchStore.MAX_WATCHES} 件の日付を見守っています。追加する前に 1 件削除してください。",
                ),
            )
        }
        WatchScheduler.ensure(context)
        return ExecResult(
            ok = true,
            summary = tr(
                "Vigilando: te avisaré cuando haya fecha",
                "Watching: I’ll tell you when there’s a date",
                "Surveillance active : je te préviens dès qu’il y a une date",
                "Wird beobachtet: Ich sage Bescheid, sobald es ein Datum gibt",
                "In osservazione: ti avviso quando c’è una data",
                "見守り中：日付が決まったらお知らせします",
            ),
            undo = {
                watches.remove(watch.id)
                if (watches.all().isEmpty()) WatchScheduler.cancel(context)
            },
        )
    }

    /** La vigilancia encontró la fecha oficial: se crea el evento de todo el día con su aviso y se avisa al usuario. */
    suspend fun completeWatch(watch: Watch, date: LocalDate, note: String) {
        val zone = ZoneId.systemDefault()
        val day = date.atStartOfDay()
        val range = EventRange(day, day, allDay = true)
        val reminder = (watch.remindBeforeDays * 1440).coerceAtLeast(0)
        val event = Event(
            title = watch.eventTitle.ifBlank { watch.topic },
            startMillis = EventStorage.startMillis(range, zone),
            endMillis = EventStorage.endMillis(range, zone),
            allDay = true,
            description = note,
            reminders = listOf(reminder),
        )
        val id = saveEvent(event, calendarIdsForNewEvent())
        WakeWidgets.refreshAll(context)
        notifyFound(watch, date, id)
    }

    private fun notifyFound(watch: Watch, date: LocalDate, eventId: Long) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_EVENT_ID, eventId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            (eventId % 100_000L).toInt(),
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = tr("Ya hay fecha", "A date is set", "La date est connue", "Das Datum steht fest", "C’è la data", "日付が決まりました")
        val day = date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(com.wakeagenda.app.i18n.appLocale()))
        val text = "${watch.eventTitle.ifBlank { watch.topic }}: $day. " + tr(
            "Lo he añadido a tu agenda.",
            "I’ve added it to your calendar.",
            "Je l’ai ajouté à ton agenda.",
            "Ich habe es in deinen Kalender eingetragen.",
            "L’ho aggiunto alla tua agenda.",
            "予定に追加しました。",
        )
        val notification = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_BASE + (eventId % 100_000L).toInt(), notification)
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones: el evento ya está en la agenda.
        }
    }

    /** Los calendarios del móvil donde se copia un evento nuevo: los de la última vez o, la primera, todos. */
    private suspend fun calendarIdsForNewEvent(): Set<Long>? {
        if (!calendarWriter.hasWritePermission()) return null
        val list = try {
            calendarSource.calendars().filter { it.writable }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        val ids = list.map { it.id }.toSet()
        val last = userPrefs.lastEventCalendarIds
        val remembered = last?.intersect(ids).orEmpty()
        return if (last == null || (remembered.isEmpty() && last.isNotEmpty())) ids else remembered
    }

    private companion object {
        const val NOTIFICATION_BASE = 61_000
    }
}
