package com.wakeagenda.app.assistant

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * Modelo del asistente IA. Todo este paquete salvo los ficheros «Assistant*Activity/ViewModel/Executor/Config»
 * es Kotlin puro (sin Android): se puede probar con JUnit sin móvil.
 */

enum class AssistantRepeat { ONCE, DAILY, WEEKDAYS, WEEKENDS, CUSTOM }

/** Mismos nombres que EventCategory de la app (el ejecutor las empareja por nombre). */
enum class AssistantCategory { PERSONAL, WORK, HEALTH, TRAVEL, STUDIES, FAMILY, BIRTHDAY, ANNIVERSARY }

/**
 * Lo que el asistente propone hacer. Nunca se ejecuta solo: la pantalla enseña cada acción y el usuario pulsa
 * «Guardar». Los datos ya vienen comprobados por [AssistantParser] (rangos, fechas futuras, textos recortados).
 */
sealed interface AssistantAction {
    /** [daysMask]: bit 0 = lunes … bit 6 = domingo (solo con [AssistantRepeat.CUSTOM]). [date] solo para las de una vez. */
    data class CreateAlarm(
        val hour: Int,
        val minute: Int,
        val date: LocalDate?,
        val repeat: AssistantRepeat,
        val daysMask: Int,
        val label: String,
    ) : AssistantAction

    /** Sin [time] es un evento de todo el día. */
    data class CreateEvent(
        val title: String,
        val date: LocalDate,
        val time: LocalTime?,
        val durationMinutes: Int,
        val location: String,
        val remindBeforeMinutes: List<Int>,
        val category: AssistantCategory,
    ) : AssistantAction

    /** Aviso puntual (suena como un temporizador con texto). */
    data class CreateReminder(val at: LocalDateTime, val text: String) : AssistantAction

    /** Vigilar una fecha que aún no existe; al salir, se crea un evento de todo el día con aviso [remindBeforeDays] antes. */
    data class WatchDate(val topic: String, val eventTitle: String, val remindBeforeDays: Int) : AssistantAction
}

/** Una fuente web que respalda la respuesta (siempre https). */
data class Source(val title: String, val url: String)

/** [dropped]: acciones que el modelo propuso pero no pasaron la comprobación (se descartan). */
data class AssistantReply(
    val text: String,
    val actions: List<AssistantAction>,
    val sources: List<Source>,
    val dropped: Int = 0,
)

/** Resultado de una comprobación semanal de «vigilar fecha». */
data class WatchOutcome(val found: Boolean, val date: LocalDate?, val note: String, val sources: List<Source>)

/** Lo que se le pregunta al asistente. [language] es el código de la app (es, en, fr, de, it, ja). */
data class AssistantRequest(
    val text: String,
    val now: java.time.ZonedDateTime,
    val language: String,
    /** País de casa del usuario (ISO de 2 letras) o null. */
    val country: String?,
    /** Premium usa el modelo más capaz (`model_premium` del contrato); el resto, el económico. */
    val premium: Boolean = false,
)

/** Una vigilancia que toca comprobar. */
data class WatchRequest(
    val topic: String,
    val now: java.time.ZonedDateTime,
    val language: String,
    val country: String?,
)

enum class FailureKind { NOT_CONFIGURED, OFFLINE, RATE_LIMITED, UNAUTHORIZED, SERVER, BAD_RESPONSE }

sealed interface AssistantOutcome<out T> {
    data class Success<T>(val value: T) : AssistantOutcome<T>
    data class Failure(val kind: FailureKind, val detail: String = "") : AssistantOutcome<Nothing>
}

/** Cómo se llega a Claude: servidor propio (clave en el servidor), clave de prueba pegada en la app, o nada. */
sealed interface AssistantEndpoint {
    data object None : AssistantEndpoint
    data class Server(val baseUrl: String) : AssistantEndpoint
    data class Direct(val apiKey: String) : AssistantEndpoint
}
