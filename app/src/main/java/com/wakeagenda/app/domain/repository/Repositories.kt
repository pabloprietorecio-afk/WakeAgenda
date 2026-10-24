package com.wakeagenda.app.domain.repository

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import kotlinx.coroutines.flow.Flow

interface AlarmRepository {
    fun observeAlarms(): Flow<List<Alarm>>
    suspend fun getAlarm(id: Long): Alarm?
    suspend fun getEnabledAlarms(): List<Alarm>
    suspend fun upsert(alarm: Alarm): Long
    suspend fun delete(id: Long)
}

interface EventRepository {
    fun observeEvents(): Flow<List<Event>>
    suspend fun getEvent(id: Long): Event?
    suspend fun getUpcoming(fromMillis: Long): List<Event>
    /** Eventos que vienen del calendario del móvil (tienen identificador externo). */
    suspend fun getImported(): List<Event>
    /** Eventos de la app que tienen copia en algún calendario del móvil. */
    suspend fun getLinked(): List<Event>
    suspend fun upsert(event: Event): Long
    suspend fun delete(id: Long)
}
