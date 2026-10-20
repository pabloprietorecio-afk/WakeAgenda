package com.wakeagenda.app.domain.usecase

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import javax.inject.Inject

class SaveAlarmUseCase @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) {
    suspend operator fun invoke(alarm: Alarm): Long {
        val id = repository.upsert(alarm)
        val saved = alarm.copy(id = id)
        if (saved.enabled) scheduler.schedule(saved) else scheduler.cancel(id)
        return id
    }
}

class SetAlarmEnabledUseCase @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) {
    suspend operator fun invoke(alarm: Alarm, enabled: Boolean) {
        val updated = alarm.copy(enabled = enabled)
        repository.upsert(updated)
        if (enabled) scheduler.schedule(updated) else {
            scheduler.cancel(alarm.id)
            scheduler.cancelSnooze(alarm.id)
        }
    }
}

class DeleteAlarmUseCase @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) {
    suspend operator fun invoke(id: Long) {
        scheduler.cancel(id)
        scheduler.cancelSnooze(id)
        repository.delete(id)
    }
}

class RescheduleAllUseCase @Inject constructor(
    private val alarms: AlarmRepository,
    private val events: EventRepository,
    private val alarmScheduler: AlarmScheduler,
    private val eventScheduler: EventReminderScheduler,
) {
    suspend operator fun invoke() {
        alarms.getEnabledAlarms().forEach(alarmScheduler::schedule)
        events.getUpcoming(System.currentTimeMillis()).forEach(eventScheduler::schedule)
    }
}

class SaveEventUseCase @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: EventReminderScheduler,
) {
    suspend operator fun invoke(event: Event): Long {
        val id = repository.upsert(event)
        scheduler.schedule(event.copy(id = id))
        return id
    }
}

class DeleteEventUseCase @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: EventReminderScheduler,
) {
    suspend operator fun invoke(id: Long) {
        scheduler.cancel(id)
        repository.delete(id)
    }
}
