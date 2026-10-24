package com.wakeagenda.app.data.repository

import com.wakeagenda.app.data.local.AlarmDao
import com.wakeagenda.app.data.local.EventDao
import com.wakeagenda.app.data.local.toDomain
import com.wakeagenda.app.data.local.toEntity
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AlarmRepositoryImpl @Inject constructor(private val dao: AlarmDao) : AlarmRepository {
    override fun observeAlarms(): Flow<List<Alarm>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override suspend fun getAlarm(id: Long): Alarm? = dao.getById(id)?.toDomain()
    override suspend fun getEnabledAlarms(): List<Alarm> = dao.getEnabled().map { it.toDomain() }
    override suspend fun upsert(alarm: Alarm): Long = dao.upsert(alarm.toEntity())
    override suspend fun delete(id: Long) = dao.delete(id)
}

class EventRepositoryImpl @Inject constructor(private val dao: EventDao) : EventRepository {
    override fun observeEvents(): Flow<List<Event>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override suspend fun getEvent(id: Long): Event? = dao.getById(id)?.toDomain()
    override suspend fun getUpcoming(fromMillis: Long): List<Event> = dao.getUpcoming(fromMillis).map { it.toDomain() }
    override suspend fun getImported(): List<Event> = dao.getImported().map { it.toDomain() }
    override suspend fun getLinked(): List<Event> = dao.getLinked().map { it.toDomain() }
    override suspend fun upsert(event: Event): Long = dao.upsert(event.toEntity())
    override suspend fun delete(id: Long) = dao.delete(id)
}
