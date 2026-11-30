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

    /**
     * Aviso inteligente: entre [from] y [until] la app comprueba [topic] (en la web o con la previsión del tiempo) y avisa
     * con [message] si se cumple [condition] (vacía = avisar con el resultado). Al cumplirse puede crear [event] y la
     * notificación lleva «Compartir» si hay [shareWith] (la app nunca envía mensajes sola).
     */
    data class SmartAlert(
        val check: SmartCheck,
        val topic: String,
        val condition: String,
        val from: LocalDateTime,
        val until: LocalDateTime,
        val message: String,
        val event: CreateEvent?,
        val shareWith: String,
    ) : AssistantAction

    /** Abrir algo de la app ya ([at] = null) o a una hora: un canal de TV, una emisora, una ruta… */
    data class OpenInApp(val target: AppTarget, val value: String, val at: LocalDateTime?) : AssistantAction
}

enum class SmartCheck { WEB, RAIN }

/** Lo que el asistente puede abrir dentro de la app (o en la app de mapas). */
enum class AppTarget { TV, RADIO, PODCAST, NEWS, WEATHER, TRIVIA, NOTES, AGENDA, ALARMS, NAVIGATE, PLACES }

/** Un turno anterior del chat, para que el asistente siga la conversación. */
data class Turn(val fromUser: Boolean, val text: String)

/** Resultado de comprobar un aviso inteligente. [settled]: ya no tiene sentido volver a comprobarlo. */
data class CheckOutcome(val met: Boolean, val settled: Boolean, val summary: String, val sources: List<Source>)

/** Una comprobación de aviso inteligente que toca hacer. */
data class CheckRequest(
    val topic: String,
    val condition: String,
    val now: java.time.ZonedDateTime,
    val language: String,
    val country: String?,
)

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
    /** Lo hablado antes en el chat (los últimos turnos). */
    val history: List<Turn> = emptyList(),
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
