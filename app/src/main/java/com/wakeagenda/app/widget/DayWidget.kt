package com.wakeagenda.app.widget

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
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

    override val sizeMode = SizeMode.Responsive(setOf(MEDIUM, LARGE, WIDE, WIDE_TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WakeWidgets.load(context, withBackground = true)
        provideContent {
            val version by WakeWidgets.version.collectAsState()
            val model by produceState(initial, version) { value = WakeWidgets.load(context, withBackground = true) }
            DayContent(model)
        }
    }

    companion object {
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)
        /** Anchos de 320 dp o más: a la izquierda, la hora grande con el tiempo y la fecha debajo; a la derecha, botones, alarma y agenda. */
        val WIDE = DpSize(320.dp, 150.dp)
        val WIDE_TALL = DpSize(320.dp, 250.dp)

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

    if (size.width >= 320.dp) {
        DayRoot(model, agenda) {
            Row(modifier = GlanceModifier.fillMaxSize().padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)) {
                WideLeft(model)
                HSpace(10.dp)
                WideRight(model, size, agenda)
            }
        }
        return
    }

    DayRoot(model, agenda) {
        Column(modifier = GlanceModifier.fillMaxSize().padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 14.dp)) {
            Header(model)
            VSpace(8.dp)
            val playback = model.playback
            if (large) {
                if (playback != null) {
                    PlaybackStrip(model, playback, GlanceModifier.fillMaxWidth().height(48.dp))
                    VSpace(8.dp)
                }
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
                    val fixed = 10 + 44 + 8 + 68 + 12 + 18 + 6 + 14 + (if (playback != null) 56 else 0)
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
                // Con la radio o la TV puestas, una franja fina arriba; la alarma y los eventos siguen debajo.
                if (playback != null) {
                    PlaybackStrip(model, playback, GlanceModifier.fillMaxWidth().height(40.dp), slim = true)
                    VSpace(6.dp)
                }
                Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    AlarmTile(model, GlanceModifier.width(if (playback != null) 112.dp else 98.dp).fillMaxHeight(), wide = playback != null)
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
}

/** Raíz del widget «Mi día»: superficie con las esquinas del sistema y, encima, el paisaje de la app si se pudo dibujar. */
@Composable
private fun DayRoot(model: WidgetModel, agenda: Action, content: @Composable () -> Unit) {
    Box(modifier = GlanceModifier.widgetRoot(model.colors.surface).clickable(agenda)) {
        model.background?.let {
            Image(
                provider = ImageProvider(it),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        content()
    }
}

/** Logo, fecha y tiempo de hoy; el micrófono, Noticias, Tiempo y Trivial, cada uno abre lo suyo sin abrir la app. */
@Composable
private fun Header(model: WidgetModel) {
    val c = model.colors
    val weather = model.weather
    Row(modifier = GlanceModifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        WidgetIcon(R.drawable.ic_widget_logo, c.accent, 22.dp)
        HSpace(6.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Label(WidgetPlanner.headerDate(model.today), c.onSurface, 14.sp, bold = true)
            Label(
                if (weather != null) "${weather.maxC}° / ${weather.minC}°"
                else model.plan.todayEvents.size.let { if (it == 0) tr("Nada en la agenda", "Nothing scheduled", "Rien de prévu", "Nichts geplant", "Niente in agenda", "予定なし") else eventCount(it) },
                c.onSurfaceSoft, 12.sp,
            )
        }
        // En los «Mi día» más estrechos no caben cuatro botones junto a la fecha: el Trivial se queda en la app.
        ActionButtons(model, size = 36.dp, iconSize = 18.dp, spread = false, trivia = LocalSize.current.width >= 300.dp)
    }
}

/**
 * Los botones de arriba: el micrófono «Háblame» (naranja y algo más grande, el protagonista), Noticias, Tiempo y, si
 * cabe, Trivial. [spread] los reparte a lo ancho en vez de pegarlos.
 */
@Composable
private fun RowScope.ActionButtons(model: WidgetModel, size: Dp, iconSize: Dp, spread: Boolean, trivia: Boolean = true) {
    val context = LocalContext.current
    val c = model.colors
    val weather = model.weather
    @Composable fun gap() { if (spread) Spacer(modifier = GlanceModifier.defaultWeight()) else HSpace(4.dp) }
    RoundIconButton(
        icon = R.drawable.ic_widget_mic,
        description = tr("Háblame", "Talk to me", "Parle-moi", "Sprich mit mir", "Parlami", "話しかけて"),
        background = c.accent, tint = c.onAccent,
        onClick = actionStartActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context)),
        size = size + 4.dp, iconSize = iconSize + 3.dp,
    )
    gap()
    RoundIconButton(
        icon = R.drawable.ic_widget_news,
        description = tr("Noticias", "News", "Actualités", "Nachrichten", "Notizie", "ニュース"),
        background = c.blueSoft, tint = c.blueText,
        onClick = actionStartActivity(WidgetLinks.popup(context, WidgetLinks.NEWS)),
        size = size, iconSize = iconSize,
    )
    gap()
    RoundIconButton(
        icon = if (weather != null) WidgetWeatherIcons.icon(weather.code) else R.drawable.ic_widget_w_partly,
        description = tr("Previsión del tiempo", "Weather forecast", "Prévisions météo", "Wettervorhersage", "Previsioni del tempo", "天気予報"),
        background = c.accentSoft, tint = c.sun,
        onClick = actionStartActivity(WidgetLinks.popup(context, WidgetLinks.WEATHER)),
        size = size, iconSize = iconSize + 2.dp,
    )
    if (!trivia) return
    gap()
    RoundIconButton(
        icon = R.drawable.ic_widget_trivia,
        description = tr("Trivial", "Trivia", "Quiz", "Quiz", "Quiz", "クイズ"),
        background = c.violetSoft, tint = c.violetText,
        onClick = actionStartActivity(WidgetLinks.open(context, WidgetLinks.TRIVIA)),
        size = size, iconSize = iconSize,
    )
}

/**
 * Izquierda del widget ancho: la hora grande y, debajo y más pequeños, el icono del tiempo con las temperaturas y la
 * fecha. Si suena la radio o la TV, todo eso sube y la onda con sus botones ocupa la parte baja.
 */
@Composable
private fun WideLeft(model: WidgetModel) {
    val context = LocalContext.current
    val c = model.colors
    val weather = model.weather
    val playback = model.playback
    // La hora lo más grande que cabe; con la radio o la TV puestas baja un poco para dejar sitio al bloque de abajo.
    val clock = RemoteViews(context.packageName, if (playback == null) R.layout.widget_clock else R.layout.widget_clock_small).apply {
        setTextColor(R.id.widget_clock, c.onSurface.getColor(context).toArgb())
    }
    Column(modifier = GlanceModifier.width(144.dp).fillMaxHeight()) {
        if (playback == null) Spacer(modifier = GlanceModifier.defaultWeight())
        AndroidRemoteViews(clock, GlanceModifier.fillMaxWidth().height(if (playback == null) 66.dp else 52.dp))
        VSpace(2.dp)
        if (weather != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(WidgetWeatherIcons.icon(weather.code), c.sun, 18.dp)
                HSpace(5.dp)
                Label("${weather.maxC}°", c.onSurface, 14.sp, bold = true)
                HSpace(4.dp)
                Label("/ ${weather.minC}°", c.onSurfaceSoft, 13.sp)
            }
        }
        Label(WidgetPlanner.headerDate(model.today), c.onSurfaceSoft, 12.sp)
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (playback != null) PlaybackBlock(model, playback)
    }
}

/** Radio o TV puesta, en la parte baja izquierda: nombre, onda que ondula, parar/reproducir y (radio) la papelera. */
@Composable
private fun PlaybackBlock(model: WidgetModel, playback: WidgetPlayback) {
    val context = LocalContext.current
    val c = model.colors
    val tone = if (playback.isTv) c.rightText else c.violetText
    val open = actionStartActivity(WidgetLinks.popup(context, if (playback.isTv) WidgetLinks.TV else WidgetLinks.RADIO))
    Column(
        modifier = GlanceModifier.fillMaxWidth().cornerRadius(14.dp).background(if (playback.isTv) c.rightSoft else c.violetSoft)
            .clickable(open).padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Label(playback.name, c.onSurface, 12.sp, bold = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (playback.live) {
                AndroidRemoteViews(
                    RemoteViews(context.packageName, if (playback.isTv) R.layout.widget_wave_green else R.layout.widget_wave_violet),
                    GlanceModifier.width(48.dp).height(24.dp),
                )
            } else {
                Box(modifier = GlanceModifier.width(48.dp).height(24.dp), contentAlignment = Alignment.CenterStart) {
                    WidgetIcon(R.drawable.ic_widget_wave_flat, tone, 32.dp)
                }
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            RoundIconButton(
                icon = if (playback.live) R.drawable.ic_widget_stop else R.drawable.ic_widget_play,
                description = if (playback.live) tr("Parar", "Stop", "Arrêter", "Stoppen", "Ferma", "停止") else tr("Reproducir", "Play", "Lire", "Abspielen", "Riproduci", "再生"),
                background = tone, tint = c.surface,
                onClick = actionRunCallback<TogglePlaybackAction>(),
                size = 26.dp, iconSize = 13.dp,
            )
            // En la radio, «parar» solo la pausa; la papelera la quita del todo. En la TV, parar ya la quita.
            if (!playback.isTv) {
                HSpace(4.dp)
                RoundIconButton(
                    icon = R.drawable.ic_widget_trash,
                    description = tr("Quitar la radio", "Remove the radio", "Retirer la radio", "Radio entfernen", "Rimuovi la radio", "ラジオを消す"),
                    background = c.tile, tint = c.onSurfaceSoft,
                    onClick = actionRunCallback<DismissPlaybackAction>(),
                    size = 26.dp, iconSize = 13.dp,
                )
            }
        }
    }
}

/** Derecha del widget ancho: los cuatro botones y, debajo, la próxima alarma y la agenda de hoy. */
@Composable
private fun RowScope.WideRight(model: WidgetModel, size: DpSize, agenda: Action) {
    val events = model.plan.todayEvents
    Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
        // Cuatro botones repartidos en lo que deja la hora grande (el micrófono, 4 dp mayor).
        val room = size.width.value - 26f - 154f
        val button = ((room - 4f - 3 * 4f) / 4f).coerceIn(30f, 36f).dp
        Row(modifier = GlanceModifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionButtons(model, size = button, iconSize = 18.dp, spread = true)
        }
        VSpace(6.dp)
        AlarmBar(model, 38.dp)
        VSpace(6.dp)
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            when {
                events.isEmpty() -> FreeDay(model, GlanceModifier.fillMaxSize())
                else -> {
                    // Filas completas que caben según la altura del tamaño (42 dp + 6 de separación); con una sola, ocupa lo que quede.
                    val rows = ((size.height.value - 24 - 46 - 44) / 48f).toInt().coerceIn(1, 4)
                    if (rows == 1) {
                        EventRow(model, events[0], null, GlanceModifier.defaultWeight(), more = events.size - 1)
                    } else {
                        val shown = if (events.size > rows) rows - 1 else events.size
                        events.take(shown).forEachIndexed { index, event ->
                            if (index > 0) VSpace(6.dp)
                            EventRow(model, event, 42.dp)
                        }
                        if (events.size > shown) {
                            VSpace(6.dp)
                            MoreRow(model, events.size - shown, agenda)
                        }
                    }
                }
            }
        }
    }
}

/** Próxima alarma en una fila (o, sin alarmas, el acceso para crear una). */
@Composable
private fun AlarmBar(model: WidgetModel, height: Dp) {
    val context = LocalContext.current
    val c = model.colors
    val alarm = model.plan.nextAlarm
    val target = if (alarm != null) WidgetLinks.alarm(alarm.alarmId) else WidgetLinks.NEW_ALARM
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(height).cornerRadius(14.dp).background(c.accentSoft)
            .clickable(actionStartActivity(WidgetLinks.open(context, target))).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alarm == null) {
            WidgetIcon(R.drawable.ic_widget_plus, c.accentText, 16.dp)
            HSpace(6.dp)
            Label(tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム"), c.accentText, 13.sp, bold = true)
            HSpace(8.dp)
            Label(tr("Sin alarmas", "No alarms", "Aucune alarme", "Keine Wecker", "Nessuna sveglia", "アラームなし"), c.onSurfaceSoft, 12.sp)
        } else {
            WidgetIcon(R.drawable.ic_widget_alarm, c.accentText, 16.dp)
            HSpace(6.dp)
            Label(alarm.time, c.onSurface, 20.sp, bold = true)
            HSpace(6.dp)
            Label(alarm.dayLabel, c.accentText, 12.sp, bold = true)
        }
    }
}

/**
 * Lo que suena (radio o TV): onda de sonido, nombre y parar. En la radio, parada, el mismo botón la reinicia.
 * La onda ondula (un ViewFlipper con ocho fotogramas) mientras suena y se aplana al parar.
 */
@Composable
private fun PlaybackStrip(model: WidgetModel, playback: WidgetPlayback, modifier: GlanceModifier, slim: Boolean = false) {
    val context = LocalContext.current
    val c = model.colors
    val tone = if (playback.isTv) c.rightText else c.violetText
    val open = actionStartActivity(WidgetLinks.popup(context, if (playback.isTv) WidgetLinks.TV else WidgetLinks.RADIO))
    Row(
        modifier = modifier.cornerRadius(16.dp).background(if (playback.isTv) c.rightSoft else c.violetSoft).clickable(open).padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (playback.live) {
            AndroidRemoteViews(
                RemoteViews(context.packageName, if (playback.isTv) R.layout.widget_wave_green else R.layout.widget_wave_violet),
                GlanceModifier.width(48.dp).height(24.dp),
            )
        } else {
            WidgetIcon(R.drawable.ic_widget_wave_flat, tone, 32.dp)
        }
        HSpace(8.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Label(playback.name, c.onSurface, 14.sp, bold = true)
            if (!slim) {
                Label(
                    when {
                        !playback.live -> tr("Parada", "Stopped", "Arrêtée", "Gestoppt", "Ferma", "停止中")
                        playback.isTv -> tr("TV en directo", "Live TV", "TV en direct", "Live-TV", "TV in diretta", "テレビ放送中")
                        else -> tr("Sonando", "Playing", "En cours", "Läuft", "In riproduzione", "再生中")
                    },
                    c.onSurfaceSoft, 12.sp,
                )
            }
        }
        val button = if (slim) 32.dp else 36.dp
        val glyph = if (slim) 16.dp else 18.dp
        RoundIconButton(
            icon = if (playback.live) R.drawable.ic_widget_stop else R.drawable.ic_widget_play,
            description = if (playback.live) tr("Parar", "Stop", "Arrêter", "Stoppen", "Ferma", "停止") else tr("Reproducir", "Play", "Lire", "Abspielen", "Riproduci", "再生"),
            background = tone, tint = c.surface,
            onClick = actionRunCallback<TogglePlaybackAction>(),
            size = button, iconSize = glyph,
        )
        // En la radio, «parar» solo la pausa y deja la franja para reanudar; la papelera la quita del todo. En la TV,
        // parar ya la quita, así que no hace falta.
        if (!playback.isTv) {
            HSpace(4.dp)
            RoundIconButton(
                icon = R.drawable.ic_widget_trash,
                description = tr("Quitar la radio", "Remove the radio", "Retirer la radio", "Radio entfernen", "Rimuovi la radio", "ラジオを消す"),
                background = c.tile, tint = c.onSurfaceSoft,
                onClick = actionRunCallback<DismissPlaybackAction>(),
                size = button, iconSize = glyph,
            )
        }
    }
}

/** Parar la TV o la radio (o reiniciar la radio parada) desde el widget. */
class TogglePlaybackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val hub = com.wakeagenda.app.morning.PlaybackHub
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (hub.tvOn) {
                hub.current.value?.stop()
            } else {
                val radio = context.widgetDeps().radioPlayer()
                when (radio.state.value.status) {
                    com.wakeagenda.app.morning.RadioStatus.Stopped, com.wakeagenda.app.morning.RadioStatus.Error -> radio.restart()
                    else -> radio.stop()
                }
            }
        }
        WakeWidgets.updateAllNow(context)
    }
}

/** Papelera de la franja: para la radio y la olvida, y el widget recupera el sitio. */
class DismissPlaybackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val hub = com.wakeagenda.app.morning.PlaybackHub
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (hub.tvOn) hub.current.value?.stop() else context.widgetDeps().radioPlayer().dismiss()
        }
        WakeWidgets.updateAllNow(context)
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
private fun EventRow(model: WidgetModel, event: WidgetEvent, height: Dp?, modifier: GlanceModifier = GlanceModifier, more: Int = 0) {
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
        if (more > 0) {
            HSpace(6.dp)
            Label("+$more", c.accentText, 12.sp, bold = true)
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
