package com.wakeagenda.app.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AlarmConstants {
    const val CHANNEL_ALARMS = "wakeagenda_alarms"
    /** Aviso discreto (sin ventana flotante) cuando la pantalla del reto ya se abre directamente. */
    const val CHANNEL_ALARMS_QUIET = "wakeagenda_alarms_quiet"
    const val CHANNEL_EVENTS = "wakeagenda_events_v2"
    /**
     * Aviso de la alarma pensado para el reloj: el aviso principal es «en curso» y Wear OS no reenvía esos al reloj,
     * así que se publica además este, normal (sin sonido en el móvil, que ya suena la alarma).
     */
    const val CHANNEL_ALARMS_WATCH = "wakeagenda_alarms_watch_v2"
    const val NOTIFICATION_ID_WATCH = 4002
    /** Aviso fijo mientras la alarma está suspendida: deja el icono de WakeAgenda en la barra hasta que vuelva a sonar. */
    const val NOTIFICATION_ID_SNOOZED = 4003
    /** «Alarma sin apagar»: la alarma se rindió al pasar el tope de insistencia. */
    const val NOTIFICATION_ID_MISSED = 4004
    /** Resumen del día (alarmas y eventos de hoy) en el panel de notificaciones. */
    const val NOTIFICATION_ID_DAY_SUMMARY = 4005
    const val CHANNEL_DAY_SUMMARY = "wakeagenda_day_summary"

    const val ACTION_FIRE = "com.wakeagenda.app.action.FIRE"
    const val ACTION_START = "com.wakeagenda.app.action.START_RING"
    /** Pulsaciones del botón STOP (cuenta atrás 3, 2, 1) para apagar la alarma sin responder al reto. */
    const val STOP_TAPS = 3
    const val ACTION_STOP = "com.wakeagenda.app.action.STOP_RING"
    const val ACTION_SNOOZE = "com.wakeagenda.app.action.SNOOZE"
    /** Calla el sonido y la vibración sin terminar la alarma (efecto final del botón STOP). */
    const val ACTION_MUTE = "com.wakeagenda.app.action.MUTE_RING"
    /**
     * Botón del altavoz: calla solo el sonido y la vibración de la alarma que suena, para poder contestar al reto en
     * silencio. A diferencia de [ACTION_MUTE] la alarma sigue viva: si nadie la apaga se suspende igualmente a los
     * [MAX_RING_MILLIS] y vuelve a sonar.
     */
    /** Botones físicos de volumen mientras suena la alarma: suben o bajan el volumen del sonido. */
    const val ACTION_VOLUME_UP = "com.wakeagenda.app.action.VOLUME_UP"
    const val ACTION_VOLUME_DOWN = "com.wakeagenda.app.action.VOLUME_DOWN"
    /** Cuánto cambia el volumen de la alarma con cada pulsación (de 0 a 1). */
    const val VOLUME_STEP = 0.1f
    /** El usuario descartó el aviso de la alarma (lo desliza fuera): se suspende [DISMISS_SNOOZE_MINUTES] minutos. */
    const val ACTION_DISMISSED = "com.wakeagenda.app.action.NOTIFICATION_DISMISSED"
    const val DISMISS_SNOOZE_MINUTES = 5
    const val ACTION_SILENCE = "com.wakeagenda.app.action.SILENCE_RING"

    /** Misma clave que lee el SavedStateHandle del ViewModel de la pantalla de alarma. */
    const val EXTRA_ALARM_ID = "alarm_id"
    const val EXTRA_IS_SNOOZE = "is_snooze"

    /** Suspensión por defecto (3 minutos); el usuario la cambia con las flechas de la pantalla de la alarma. */
    const val SNOOZE_MINUTES = 3

    /** Si nadie interactúa, tras este tiempo la alarma se suspende automáticamente. */
    const val MAX_RING_MILLIS = 15 * 60 * 1000L

    /** Margen para que la pantalla del reto se abra sola antes de sacar flotando el aviso de la alarma. */
    const val HEADS_UP_CHECK_MILLIS = 2_000L

    const val NOTIFICATION_ID_RING = 4001

    /**
     * Los eventos con «Recordatorio con alarma» suenan por el mismo servicio que las alarmas con un identificador
     * propio: este desplazamiento más el id del evento (las alarmas reales nunca llegan a tanto).
     */
    const val EVENT_ALARM_BASE = 1_000_000_000L
    /**
     * El temporizador suena por el mismo camino que una alarma (reto de preguntas, suspensión, aviso…) con este
     * identificador propio; no existe en la base de datos de alarmas.
     */
    const val TIMER_ALARM_ID = 2_000_000_000L
    /** Identificador de alarma de un temporizador: [TIMER_ALARM_ID] más su [timerId] correlativo. */
    fun timerAlarmId(timerId: Long): Long = TIMER_ALARM_ID + timerId
    fun timerIdOf(alarmId: Long): Long = alarmId - TIMER_ALARM_ID
    /** Cada temporizador usa su propio id a partir de [TIMER_ALARM_ID]; los eventos quedan por debajo. */
    fun isTimerAlarm(alarmId: Long): Boolean = alarmId >= TIMER_ALARM_ID
    fun eventAlarmId(eventId: Long): Long = EVENT_ALARM_BASE + eventId
    fun isEventAlarm(alarmId: Long): Boolean = alarmId in EVENT_ALARM_BASE until TIMER_ALARM_ID
    fun eventIdOf(alarmId: Long): Long = alarmId - EVENT_ALARM_BASE
}

/** Estado en proceso de la alarma que está sonando; la pantalla lo observa para cerrarse. */
object RingingState {
    private val _alarmId = MutableStateFlow<Long?>(null)
    val alarmId: StateFlow<Long?> = _alarmId.asStateFlow()

    private val _session = MutableStateFlow(0)
    /**
     * Número de la «sesión» de alarma: sube cada vez que EMPIEZA a sonar una alarma (también si otra seguía abierta).
     * Las pantallas lo observan para descartar lo de la alarma anterior (reto a medias, resumen, radio, voz)
     * y empezar de cero con la nueva.
     */
    val session: StateFlow<Int> = _session.asStateFlow()

    fun set(id: Long?) {
        _alarmId.value = id
        _muted.value = false
        // Después de fijar el id: quien reacciona al cambio de sesión ya ve la alarma nueva.
        if (id != null) _session.value += 1
    }

    private val _screenAlarmId = MutableStateFlow<Long?>(null)
    /**
     * Alarma cuya pantalla está abierta (también durante el resumen de la mañana y las noticias, cuando la alarma
     * ya no suena). Al abrir la app se vuelve a esa pantalla.
     */
    val screenAlarmId: StateFlow<Long?> = _screenAlarmId.asStateFlow()
    fun setScreenAlarm(id: Long?) { _screenAlarmId.value = id }

    private val _muted = MutableStateFlow(false)
    /** `true` si el usuario ha callado el sonido de la alarma que está sonando (sigue activa, solo sin sonido). */
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    fun setMuted(value: Boolean) { _muted.value = value }
}
