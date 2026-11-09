package com.wakeagenda.app.widget

import android.content.Context
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wakeagenda.app.alarm.RingingState
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.quiz.QuestionHistory
import com.wakeagenda.app.ui.theme.ThemeMode
import com.wakeagenda.app.weather.WeatherService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Lo que necesitan los widgets de Hilt (los receptores de Glance no admiten inyección directa). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun alarmRepository(): AlarmRepository
    fun eventRepository(): EventRepository
    fun userPrefs(): UserPrefs
    fun weatherService(): WeatherService
    fun questionHistory(): QuestionHistory
    fun radioPlayer(): com.wakeagenda.app.morning.RadioPlayer
    fun sceneryRepository(): com.wakeagenda.app.scenery.SceneryRepository
}

internal fun Context.widgetDeps(): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/** Tiempo de hoy en la ciudad del usuario, guardado para pintarlo sin red. */
data class WidgetWeather(val code: Int, val maxC: Int, val minC: Int, val place: String)

/** Todo lo que pinta cualquiera de los widgets, leído de una vez. */
data class WidgetModel(
    val colors: WidgetColors,
    val plan: WidgetPlan,
    val today: LocalDate,
    val weather: WidgetWeather?,
    /** Alarma (o temporizador, o evento con alarma) sonando ahora; null si no suena nada. */
    val ringing: Boolean,
    /** Lo que suena ahora (radio o TV) para la franja del widget «Mi día»; null si no hay nada puesto. */
    val playback: WidgetPlayback? = null,
    /** Paisaje de la app con el cielo de hoy, de fondo del widget «Mi día»; null si no se ha pedido o no se pudo dibujar. */
    val background: android.graphics.Bitmap? = null,
)

/** Radio o TV puesta. [live] suena (o conecta); si no, la radio está parada y se puede reiniciar. */
data class WidgetPlayback(val isTv: Boolean, val name: String, val live: Boolean)

/**
 * Datos de los widgets y su actualización.
 *
 * - [refreshAll] repinta los tres. Se llama al cambiar alarmas o agenda (desde el resumen del día, que ya sigue esos
 *   cambios y se revisa al pasar cada alarma, al acabar cada evento y a medianoche), al empezar y acabar de sonar una
 *   alarma, al salir de la app (por si cambió el tema o el idioma) y al renovar el tiempo.
 * - [version] sube en cada [refreshAll]: los widgets que siguen abiertos lo observan y vuelven a leer los datos.
 */
object WakeWidgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private const val PREFS = "wakeagenda_widgets"
    private const val KEY_W_DAY = "weather_day"
    private const val KEY_W_CODE = "weather_code"
    private const val KEY_W_MAX = "weather_max"
    private const val KEY_W_MIN = "weather_min"
    private const val KEY_W_PLACE = "weather_place"
    private const val KEY_W_AT = "weather_at"
    private const val WEATHER_MAX_AGE_MS = 3 * 60 * 60 * 1000L

    private const val WORK_PERIODIC = "widget_weather_periodic"
    private const val WORK_NOW = "widget_weather_now"

    /** Repinta los tres widgets (si hay alguno en la pantalla de inicio). Seguro de llamar desde cualquier hilo. */
    fun refreshAll(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { updateAllNow(app) } }
    }

    suspend fun updateAllNow(context: Context) {
        _version.value += 1
        if (!hasAnyWidget(context)) return
        NextAlarmWidget().updateAll(context)
        DayWidget().updateAll(context)
        QuestionWidget().updateAll(context)
        // Si el tiempo guardado es de otro día o tiene más de 3 horas, se pide uno nuevo (con red, en segundo plano).
        if (DayWidget.isPlaced(context) && weatherIsStale(context)) requestWeather(context)
    }

    private suspend fun hasAnyWidget(context: Context): Boolean = runCatching {
        val manager = GlanceAppWidgetManager(context)
        manager.getGlanceIds(NextAlarmWidget::class.java).isNotEmpty() ||
            manager.getGlanceIds(DayWidget::class.java).isNotEmpty() ||
            manager.getGlanceIds(QuestionWidget::class.java).isNotEmpty()
    }.getOrDefault(true)

    /** Lee alarmas, agenda, tema y tiempo guardado. */
    suspend fun load(context: Context, withBackground: Boolean = false): WidgetModel {
        val deps = context.widgetDeps()
        val now = ZonedDateTime.now()
        val alarms = runCatching { deps.alarmRepository().observeAlarms().first() }.getOrDefault(emptyList())
        val events = runCatching { deps.eventRepository().observeEvents().first() }.getOrDefault(emptyList())
        val mode = runCatching { deps.userPrefs().themeMode.value }.getOrDefault(ThemeMode.SYSTEM)
        val colors = WidgetColors.forMode(mode)
        val weather = storedWeather(context, now.toLocalDate())
        return WidgetModel(
            colors = colors,
            plan = WidgetPlanner.build(alarms, events, now),
            today = now.toLocalDate(),
            weather = weather,
            ringing = RingingState.alarmId.value != null,
            playback = playback(deps),
            background = if (withBackground) background(context, deps, mode, weather, now.hour, colors) else null,
        )
    }

    private data class BackgroundKey(
        val scene: com.wakeagenda.app.scenery.SceneSpec,
        val sky: com.wakeagenda.app.ui.components.SkyKind,
        val hour: Int,
        val dark: Boolean,
        val mode: ThemeMode,
    )

    private var backgroundKey: BackgroundKey? = null
    private var backgroundBitmap: android.graphics.Bitmap? = null

    /** El paisaje de la app con el cielo de ahora; se vuelve a dibujar solo si cambia la escena, el cielo, la hora o el tema. */
    private fun background(
        context: Context,
        deps: WidgetEntryPoint,
        mode: ThemeMode,
        weather: WidgetWeather?,
        hour: Int,
        colors: WidgetColors,
    ): android.graphics.Bitmap? = runCatching {
        val dark = when (mode) {
            ThemeMode.DARK, ThemeMode.MIDNIGHT, ThemeMode.GOLD -> true
            ThemeMode.SYSTEM ->
                (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            else -> false
        }
        val sky = com.wakeagenda.app.ui.components.skyKindFor(weather?.code)
        val key = BackgroundKey(deps.sceneryRepository().scene.value, sky, hour, dark, mode)
        val cached = synchronized(this) { if (key == backgroundKey) backgroundBitmap else null }
        if (cached != null) return@runCatching cached
        val surface = colors.surface.getColor(context)
        val bitmap = com.wakeagenda.app.ui.components
            .renderWidgetBackground(key.scene, sky, hour, dark, mode, surface, 900, 450)
            .asAndroidBitmap()
        synchronized(this) {
            backgroundKey = key
            backgroundBitmap = bitmap
        }
        bitmap
    }.getOrNull()

    /** La TV si está puesta; si no, la radio (sonando o parada, como la franja de Inicio). */
    private fun playback(deps: WidgetEntryPoint): WidgetPlayback? {
        if (com.wakeagenda.app.morning.PlaybackHub.tvOn) {
            return WidgetPlayback(true, com.wakeagenda.app.morning.PlaybackHub.tvName ?: "TV", true)
        }
        val radio = runCatching { deps.radioPlayer().state.value }.getOrNull() ?: return null
        val name = radio.station ?: return null
        return when (radio.status) {
            com.wakeagenda.app.morning.RadioStatus.Playing, com.wakeagenda.app.morning.RadioStatus.Loading -> WidgetPlayback(false, name, true)
            com.wakeagenda.app.morning.RadioStatus.Stopped -> WidgetPlayback(false, name, false)
            else -> null
        }
    }

    private var hubWatching = false

    /** Repinta los widgets cuando la radio o la TV empiezan o paran (una sola vez por proceso). */
    fun watchPlayback(context: Context) {
        if (hubWatching) return
        hubWatching = true
        val app = context.applicationContext
        scope.launch {
            com.wakeagenda.app.morning.PlaybackHub.current.collect {
                kotlinx.coroutines.delay(400)
                refreshAll(app)
            }
        }
    }

    // --- Tiempo de hoy ---

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** El tiempo guardado si es de [today]; null si no hay o es de otro día. */
    fun storedWeather(context: Context, today: LocalDate): WidgetWeather? {
        val p = prefs(context)
        if (p.getLong(KEY_W_DAY, Long.MIN_VALUE) != today.toEpochDay()) return null
        return WidgetWeather(
            code = p.getInt(KEY_W_CODE, 0),
            maxC = p.getInt(KEY_W_MAX, 0),
            minC = p.getInt(KEY_W_MIN, 0),
            place = p.getString(KEY_W_PLACE, "").orEmpty(),
        )
    }

    private fun weatherIsStale(context: Context): Boolean {
        val p = prefs(context)
        val today = LocalDate.now().toEpochDay()
        return p.getLong(KEY_W_DAY, Long.MIN_VALUE) != today ||
            System.currentTimeMillis() - p.getLong(KEY_W_AT, 0L) > WEATHER_MAX_AGE_MS
    }

    /** Consulta el tiempo de hoy en la ciudad del usuario y lo guarda. false si no hay ciudad o no hay red. */
    suspend fun fetchWeather(context: Context): Boolean {
        val deps = context.widgetDeps()
        val home = deps.userPrefs().homePlace.value ?: return false
        val zone = ZoneId.systemDefault()
        val data = deps.weatherService().load(home.latitude, home.longitude, zone) ?: return false
        val today = LocalDate.now(zone)
        val day = data.day(today) ?: return false
        prefs(context).edit()
            .putLong(KEY_W_DAY, today.toEpochDay())
            .putInt(KEY_W_CODE, day.code)
            .putInt(KEY_W_MAX, day.maxC)
            .putInt(KEY_W_MIN, day.minC)
            .putString(KEY_W_PLACE, home.name)
            .putLong(KEY_W_AT, System.currentTimeMillis())
            .apply()
        return true
    }

    /** Renovación periódica del tiempo (cada 3 horas, con red) mientras haya un widget «Mi día». */
    fun schedulePeriodicWeather(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<WidgetWeatherWorker>(3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }
        requestWeather(context)
    }

    fun cancelPeriodicWeather(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_PERIODIC) }
    }

    /** Una consulta del tiempo en cuanto haya red (si ya hay una pendiente, no se duplica). */
    fun requestWeather(context: Context) {
        runCatching {
            val request = OneTimeWorkRequestBuilder<WidgetWeatherWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.KEEP, request)
        }
    }
}

/** Renueva el tiempo de hoy para «Mi día» y repinta los widgets. */
class WidgetWeatherWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ok = runCatching { WakeWidgets.fetchWeather(applicationContext) }.getOrDefault(false)
        // Con el tiempo ya fresco, repintar no vuelve a pedirlo.
        if (ok) runCatching { WakeWidgets.updateAllNow(applicationContext) }
        return Result.success()
    }
}
