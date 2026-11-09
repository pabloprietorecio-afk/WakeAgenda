package com.wakeagenda.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr

/**
 * Widget «Mi día» (4 × 2 a 4 × 4 y más): fecha, tiempo de hoy en tu ciudad, la próxima alarma y los eventos de hoy que
 * quedan, con botones para dictar un evento y crear uno. Tocar un evento abre su ficha; tocar la alarma, la alarma.
 */
class DayWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WakeWidgets.load(context)
        provideContent {
            val version by WakeWidgets.version.collectAsState()
            val model by produceState(initial, version) { value = WakeWidgets.load(context) }
            DayContent(model)
        }
    }

    companion object {
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)

        /** true si hay al menos un widget «Mi día» en la pantalla de inicio (solo entonces se consulta el tiempo). */
        suspend fun isPlaced(context: Context): Boolean =
            runCatching { GlanceAppWidgetManager(context).getGlanceIds(DayWidget::class.java).isNotEmpty() }.getOrDefault(false)
    }
}

class DayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WakeWidgets.schedulePeriodicWeather(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WakeWidgets.cancelPeriodicWeather(context)
    }
}

@Composable
private fun DayContent(model: WidgetModel) {
    val context = LocalContext.current
    val c = model.colors
    val size = LocalSize.current
    val large = size.height >= 250.dp
    val events = model.plan.todayEvents
    val agenda = actionStartActivity(WidgetLinks.open(context, WidgetLinks.AGENDA))

    Column(modifier = GlanceModifier.widgetRoot(c.surface).clickable(agenda).padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 14.dp)) {
        Header(model)
        VSpace(8.dp)
        if (large) {
            Row(modifier = GlanceModifier.fillMaxWidth().height(68.dp)) {
                AlarmTile(model, GlanceModifier.defaultWeight().fillMaxHeight(), wide = true)
                HSpace(10.dp)
                WeatherTile(model, GlanceModifier.defaultWeight().fillMaxHeight())
            }
            VSpace(12.dp)
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日"), c.onSurface, 13.sp, bold = true, modifier = GlanceModifier.defaultWeight())
                if (events.isNotEmpty()) Label(eventCount(events.size), c.onSurfaceSoft, 12.sp)
            }
            VSpace(6.dp)
            if (events.isEmpty()) {
                FreeDay(model, GlanceModifier.fillMaxWidth().defaultWeight())
            } else {
                // Filas que caben (42 dp + 6 de separación), como mucho 4 (Glance admite 10 hijos por columna); si hay
                // más eventos, la última fila dice cuántos faltan y abre la agenda.
                val fixed = 10 + 44 + 8 + 68 + 12 + 18 + 6 + 14
                val rows = ((size.height.value - fixed) / 48f).toInt().coerceIn(1, 4)
                val shown = if (events.size > rows) rows - 1 else events.size
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    events.take(shown).forEachIndexed { index, event ->
                        if (index > 0) VSpace(6.dp)
                        EventRow(model, event, 42.dp)
                    }
                    if (events.size > shown) {
                        if (shown > 0) VSpace(6.dp)
                        MoreRow(model, events.size - shown, agenda)
                    }
                }
            }
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                AlarmTile(model, GlanceModifier.width(98.dp).fillMaxHeight(), wide = false)
                HSpace(10.dp)
                Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                    when {
                        events.isEmpty() -> FreeDay(model, GlanceModifier.fillMaxSize())
                        else -> {
                            EventRow(model, events[0], null, GlanceModifier.defaultWeight())
                            if (events.size > 1) {
                                VSpace(8.dp)
                                if (events.size == 2) EventRow(model, events[1], null, GlanceModifier.defaultWeight())
                                else MoreRow(model, events.size - 1, agenda, GlanceModifier.defaultWeight(), first = events[1])
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Logo, fecha y tiempo; micrófono (evento dictado) y + (evento nuevo). */
@Composable
private fun Header(model: WidgetModel) {
    val context = LocalContext.current
    val c = model.colors
    Row(modifier = GlanceModifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        WidgetIcon(R.drawable.ic_widget_logo, c.accent, 28.dp)
        HSpace(10.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Label(WidgetPlanner.headerDate(model.today), c.onSurface, 15.sp, bold = true)
            val weather = model.weather
            if (weather != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WidgetIcon(WidgetWeatherIcons.icon(weather.code), c.sun, 14.dp)
                    HSpace(4.dp)
                    Label(
                        "${weather.maxC}° / ${weather.minC}°" + (weather.place.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                        c.onSurfaceSoft, 12.sp,
                    )
                }
            } else {
                Label(
                    model.plan.todayEvents.size.let { if (it == 0) tr("Nada en la agenda", "Nothing scheduled", "Rien de prévu", "Nichts geplant", "Niente in agenda", "予定なし") else eventCount(it) },
                    c.onSurfaceSoft, 12.sp,
                )
            }
        }
        RoundIconButton(
            icon = R.drawable.ic_widget_mic,
            description = tr("Dictar un evento", "Dictate an event", "Dicter un événement", "Termin diktieren", "Detta un evento", "予定を音声入力"),
            background = c.blueSoft,
            tint = c.blueText,
            onClick = actionStartActivity(WidgetLinks.open(context, WidgetLinks.DICTATE_EVENT)),
            iconSize = 20.dp,
        )
        HSpace(8.dp)
        RoundIconButton(
            icon = R.drawable.ic_widget_plus,
            description = tr("Nuevo evento", "New event", "Nouvel événement", "Neuer Termin", "Nuovo evento", "新しい予定"),
            background = c.accent,
            tint = c.onAccent,
            onClick = actionStartActivity(WidgetLinks.open(context, WidgetLinks.NEW_EVENT)),
        )
    }
}

/** Próxima alarma (o, sin alarmas, un acceso para crear una). */
@Composable
private fun AlarmTile(model: WidgetModel, modifier: GlanceModifier, wide: Boolean) {
    val context = LocalContext.current
    val c = model.colors
    val alarm = model.plan.nextAlarm
    val target = if (alarm != null) WidgetLinks.alarm(alarm.alarmId) else WidgetLinks.NEW_ALARM
    Column(
        modifier = modifier
            .cornerRadius(16.dp)
            .background(c.accentSoft)
            .clickable(actionStartActivity(WidgetLinks.open(context, target)))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alarm == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.ic_widget_plus, c.accentText, 16.dp)
                HSpace(4.dp)
                Label(tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム"), c.accentText, 13.sp, bold = true)
            }
            Label(tr("Sin alarmas", "No alarms", "Aucune alarme", "Keine Wecker", "Nessuna sveglia", "アラームなし"), c.onSurfaceSoft, 12.sp, maxLines = 2)
            return@Column
        }
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.ic_widget_alarm, c.accentText, 18.dp)
                HSpace(6.dp)
                Label(alarm.time, c.onSurface, 24.sp, bold = true)
            }
            Label(alarm.dayLabel, c.accentText, 12.sp, bold = true)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.ic_widget_alarm, c.accentText, 14.dp)
                HSpace(5.dp)
                Label(tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム"), c.accentText, 12.sp, bold = true)
            }
            Label(alarm.time, c.onSurface, 26.sp, bold = true)
            Label(alarm.dayLabel, c.accentText, 12.sp)
        }
    }
}

/** Tiempo de hoy en grande (solo en el tamaño 4 × 4). */
@Composable
private fun WeatherTile(model: WidgetModel, modifier: GlanceModifier) {
    val c = model.colors
    val weather = model.weather
    Column(
        modifier = modifier.cornerRadius(16.dp).background(c.blueSoft).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (weather == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.ic_widget_w_partly, c.sun, 18.dp)
                HSpace(6.dp)
                Label(tr("Tiempo", "Weather", "Météo", "Wetter", "Meteo", "天気"), c.onSurface, 14.sp, bold = true)
            }
            Label(
                tr("Elige tu ciudad en Ajustes", "Choose your city in Settings", "Choisis ta ville dans Réglages", "Wähle deine Stadt in Optionen", "Scegli la tua città in Opzioni", "設定で都市を選択"),
                c.onSurfaceSoft, 12.sp, maxLines = 2,
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetIcon(WidgetWeatherIcons.icon(weather.code), c.sun, 18.dp)
            HSpace(6.dp)
            Label("${weather.maxC}°", c.onSurface, 24.sp, bold = true)
            HSpace(4.dp)
            Label("/ ${weather.minC}°", c.onSurfaceSoft, 13.sp)
        }
        Label(
            WidgetWeatherIcons.label(weather.code) + (weather.place.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
            c.onSurfaceSoft, 12.sp,
        )
    }
}

/** Un evento: icono de su categoría, título y «hora · lugar». */
@Composable
private fun EventRow(model: WidgetModel, event: WidgetEvent, height: Dp?, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    val c = model.colors
    val sized = if (height != null) modifier.fillMaxWidth().height(height) else modifier.fillMaxWidth()
    Row(
        modifier = sized
            .cornerRadius(14.dp)
            .background(c.tile)
            .clickable(actionStartActivity(WidgetLinks.event(context, event.eventId, event.occurrenceMillis)))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier.size(30.dp).cornerRadius(10.dp).background(c.softFor(event.category, event.colorArgb)),
            contentAlignment = Alignment.Center,
        ) {
            WidgetIcon(event.category.widgetIcon(), c.iconFor(event.category, event.colorArgb), 16.dp)
        }
        HSpace(10.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Label(event.title, c.onSurface, 13.sp, bold = true)
            Label(listOf(event.time, event.place).filter { it.isNotBlank() }.joinToString(" · "), c.onSurfaceSoft, 11.5.sp)
        }
    }
}

/** «+3 más» (abre la agenda). En el tamaño pequeño enseña además el título del siguiente evento. */
@Composable
private fun MoreRow(model: WidgetModel, more: Int, agenda: Action, modifier: GlanceModifier = GlanceModifier.height(42.dp), first: WidgetEvent? = null) {
    val c = model.colors
    Row(
        modifier = modifier.fillMaxWidth().cornerRadius(14.dp).background(c.tile).clickable(agenda).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier.size(30.dp).cornerRadius(10.dp).background(c.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Label("+$more", c.accentText, 12.sp, bold = true)
        }
        HSpace(10.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (first != null) {
                Label(first.title, c.onSurface, 13.sp, bold = true)
                Label(
                    tr("y $more más hoy", "and $more more today", "et $more de plus aujourd’hui", "und $more weitere heute", "e altri $more oggi", "今日はほか ${more} 件"),
                    c.onSurfaceSoft, 11.5.sp,
                )
            } else {
                Label(
                    tr("$more más hoy", "$more more today", "$more de plus aujourd’hui", "$more weitere heute", "Altri $more oggi", "今日はほか ${more} 件"),
                    c.onSurface, 13.sp, bold = true,
                )
            }
        }
        WidgetIcon(R.drawable.ic_widget_chevron, c.onSurfaceSoft, 16.dp)
    }
}

/** Sin eventos hoy: un mensaje con intención (nunca un hueco vacío). */
@Composable
private fun FreeDay(model: WidgetModel, modifier: GlanceModifier) {
    val context = LocalContext.current
    val c = model.colors
    Row(
        modifier = modifier.cornerRadius(14.dp).background(c.tile)
            .clickable(actionStartActivity(WidgetLinks.open(context, WidgetLinks.NEW_EVENT)))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier.size(36.dp).cornerRadius(18.dp).background(c.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            WidgetIcon(R.drawable.ic_widget_w_sun, c.accentText, 20.dp)
        }
        HSpace(10.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Label(tr("Día libre", "Free day", "Journée libre", "Freier Tag", "Giornata libera", "予定のない日"), c.onSurface, 14.sp, bold = true)
            Label(
                tr("Nada más hoy. ¿Añadimos algo?", "Nothing else today. Add something?", "Rien d’autre aujourd’hui. On ajoute quelque chose ?", "Heute nichts mehr. Etwas hinzufügen?", "Nient’altro oggi. Aggiungiamo qualcosa?", "今日はもう予定なし。追加する？"),
                c.onSurfaceSoft, 12.sp, maxLines = 2,
            )
        }
    }
}

private fun eventCount(n: Int): String =
    if (n == 1) tr("1 evento", "1 event", "1 événement", "1 Termin", "1 evento", "予定 1 件")
    else tr("$n eventos", "$n events", "$n événements", "$n Termine", "$n eventi", "予定 ${n} 件")

/** Icono y texto corto del tiempo a partir del código WMO del día. */
internal object WidgetWeatherIcons {
    fun icon(code: Int): Int = when (code) {
        0, 1 -> R.drawable.ic_widget_w_sun
        2 -> R.drawable.ic_widget_w_partly
        3 -> R.drawable.ic_widget_w_cloud
        45, 48 -> R.drawable.ic_widget_w_fog
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_widget_w_snow
        95, 96, 99 -> R.drawable.ic_widget_w_storm
        in 51..67, in 80..82 -> R.drawable.ic_widget_w_rain
        else -> R.drawable.ic_widget_w_cloud
    }

    fun label(code: Int): String = when (code) {
        0, 1 -> tr("Soleado", "Sunny", "Ensoleillé", "Sonnig", "Soleggiato", "晴れ")
        2 -> tr("Algo nuboso", "Partly cloudy", "Éclaircies", "Teils bewölkt", "Poco nuvoloso", "晴れ時々曇り")
        3 -> tr("Nublado", "Cloudy", "Nuageux", "Bewölkt", "Nuvoloso", "曇り")
        45, 48 -> tr("Niebla", "Fog", "Brouillard", "Nebel", "Nebbia", "霧")
        71, 73, 75, 77, 85, 86 -> tr("Nieve", "Snow", "Neige", "Schnee", "Neve", "雪")
        95, 96, 99 -> tr("Tormenta", "Storm", "Orage", "Gewitter", "Temporale", "雷雨")
        in 51..67, in 80..82 -> tr("Lluvia", "Rain", "Pluie", "Regen", "Pioggia", "雨")
        else -> tr("Nublado", "Cloudy", "Nuageux", "Bewölkt", "Nuvoloso", "曇り")
    }
}
