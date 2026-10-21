package com.wakeagenda.app.weather

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.repository.EventRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mantiene al día el tiempo previsto de los eventos con ubicación: la previsión guardada al crear el
 * evento envejece, así que se renueva (como mucho cada 3 horas) para los eventos de los próximos días.
 * Si no hay red o la consulta falla, se conserva el último dato guardado.
 */
@Singleton
class EventWeatherRefresher @Inject constructor(
    private val repository: EventRepository,
    private val weather: WeatherService,
) {
    private val mutex = Mutex()

    suspend fun refresh(events: List<Event>, nowMillis: Long = System.currentTimeMillis()) {
        val candidates = events.filter { it.location.isNotBlank() && isInForecastRange(it, nowMillis) }
        if (candidates.isEmpty()) return
        mutex.withLock {
            for (candidate in candidates) {
                // Se relee el evento: otra pantalla pudo renovarlo mientras esperábamos.
                val event = repository.getEvent(candidate.id) ?: continue
                if (nowMillis - event.weatherUpdatedAt < MIN_REFRESH_MILLIS) continue
                val start = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault())
                val place = if (event.latitude != null && event.longitude != null) {
                    Place(event.location, "", "", event.latitude, event.longitude)
                } else null
                val result = weather.forecastFor(event.location, start.toLocalDate(), place, start.toLocalTime())
                if (result is WeatherResult.Success) {
                    repository.upsert(
                        event.copy(
                            weatherAdvice = result.forecast.advice,
                            weatherCode = result.forecast.code,
                            weatherTempC = result.forecast.tempC,
                            weatherUpdatedAt = nowMillis,
                        ),
                    )
                }
            }
        }
    }

    private fun isInForecastRange(event: Event, nowMillis: Long): Boolean {
        val date = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        return !date.isBefore(today) && !date.isAfter(today.plusDays(MAX_DAYS_AHEAD))
    }

    private companion object {
        const val MIN_REFRESH_MILLIS = 3 * 60 * 60 * 1000L
        const val MAX_DAYS_AHEAD = 15L
    }
}
