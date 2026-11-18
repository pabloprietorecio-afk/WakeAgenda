package com.wakeagenda.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Widget «Próxima alarma» (2 × 1 a 2 × 2 y más). Enseña la hora de la próxima alarma, qué día suena y su repetición,
 * con un botón para crear otra. Mientras una alarma suena pasa a naranja con «Responder», que lleva a las preguntas:
 * desde el widget nunca se puede apagar ni posponer (eso rompería el reto de las 3 preguntas).
 */
class NextAlarmWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WakeWidgets.load(context)
        provideContent {
            // Cada repintado pedido por la app sube la versión: así un widget que sigue abierto vuelve a leer los datos.
            val version by WakeWidgets.version.collectAsState()
            val model by produceState(initial, version) { value = WakeWidgets.load(context) }
            NextAlarmContent(model)
        }
    }

    companion object {
        val COMPACT = DpSize(110.dp, 40.dp)
        val MEDIUM = DpSize(110.dp, 110.dp)
        val LARGE = DpSize(110.dp, 150.dp)
    }
}

class NextAlarmWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextAlarmWidget()
}

@Composable
private fun NextAlarmContent(model: WidgetModel) {
    val context = LocalContext.current
    val compact = LocalSize.current.height < 100.dp
    val alarm = model.plan.nextAlarm
    when {
        model.ringing -> Ringing(model.colors, compact, actionStartActivity(WidgetLinks.open(context, null)))
        alarm == null -> NoAlarm(
            model.colors, compact,
            add = actionStartActivity(WidgetLinks.open(context, WidgetLinks.NEW_ALARM)),
            voice = actionStartActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context)),
        )
        else -> NextAlarm(
            colors = model.colors,
            alarm = alarm,
            compact = compact,
            large = LocalSize.current.height >= 150.dp,
            open = actionStartActivity(WidgetLinks.open(context, WidgetLinks.alarm(alarm.alarmId))),
            add = actionStartActivity(WidgetLinks.open(context, WidgetLinks.NEW_ALARM)),
            voice = actionStartActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context)),
        )
    }
}

@Composable
private fun NextAlarm(colors: WidgetColors, alarm: NextAlarmInfo, compact: Boolean, large: Boolean, open: Action, add: Action, voice: Action) {
    if (compact) {
        CompactRow(
            background = colors.surface,
            disc = colors.accent,
            discIcon = R.drawable.ic_widget_alarm,
            discTint = colors.onAccent,
            title = alarm.time,
            titleColor = colors.onSurface,
            subtitle = alarm.dayLabel,
            subtitleColor = colors.onSurfaceSoft,
            onClick = open,
        )
        return
    }
    Box(modifier = GlanceModifier.widgetRoot(colors.surface).clickable(open), contentAlignment = Alignment.BottomEnd) {
        Orbit(colors.accent)
        Column(modifier = GlanceModifier.fillMaxSize().padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 14.dp)) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.ic_widget_alarm, colors.accentText, 16.dp)
                HSpace(6.dp)
                Label(alarm.dayLabel, colors.accentText, 13.sp, bold = true, modifier = GlanceModifier.defaultWeight())
                VoiceButton(colors, voice)
                HSpace(6.dp)
                RoundIconButton(
                    icon = R.drawable.ic_widget_plus,
                    description = tr("Nueva alarma", "New alarm", "Nouvelle alarme", "Neuer Wecker", "Nuova sveglia", "新しいアラーム"),
                    background = colors.accent,
                    tint = colors.onAccent,
                    onClick = add,
                )
            }
            Label(alarm.time, colors.onSurface, if (large) 46.sp else 40.sp, bold = true)
            if (alarm.detail.isNotBlank()) {
                Label(alarm.detail, colors.onSurfaceSoft, 12.sp, maxLines = if (large) 2 else 1, modifier = GlanceModifier.padding(end = 8.dp))
            }
        }
    }
}

@Composable
private fun Ringing(colors: WidgetColors, compact: Boolean, open: Action) {
    val now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    val ringing = tr("Sonando", "Ringing", "Ça sonne", "Klingelt", "Sta suonando", "鳴っています")
    val answer = tr("Responder", "Answer", "Répondre", "Antworten", "Rispondi", "答える")
    if (compact) {
        CompactRow(
            background = colors.accent,
            disc = colors.onAccent,
            discIcon = R.drawable.ic_widget_bell,
            discTint = colors.accent,
            title = ringing,
            titleColor = colors.onAccent,
            subtitle = answer,
            subtitleColor = colors.onAccent,
            onClick = open,
        )
        return
    }
    Box(modifier = GlanceModifier.widgetRoot(colors.accent).clickable(open), contentAlignment = Alignment.BottomEnd) {
        Orbit(colors.onAccent)
        Column(modifier = GlanceModifier.fillMaxSize().padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetIcon(R.drawable.ic_widget_bell, colors.onAccent, 16.dp)
                HSpace(6.dp)
                Label(ringing, colors.onAccent, 13.sp, bold = true)
            }
            Label(now, colors.onAccent, 40.sp, bold = true)
            Label(
                tr("Responde 3 preguntas", "Answer 3 questions", "Réponds à 3 questions", "Beantworte 3 Fragen", "Rispondi a 3 domande", "3 問に答えてね"),
                colors.onAccent, 12.sp, bold = true,
            )
            Spacer(GlanceModifier.defaultWeight())
            PillButton(
                text = answer,
                background = colors.onAccent,
                content = colors.accent,
                onClick = open,
                modifier = GlanceModifier.fillMaxWidth(),
                icon = R.drawable.ic_widget_chevron,
            )
        }
    }
}

@Composable
private fun NoAlarm(colors: WidgetColors, compact: Boolean, add: Action, voice: Action) {
    val title = tr("Sin alarmas", "No alarms", "Aucune alarme", "Keine Wecker", "Nessuna sveglia", "アラームなし")
    if (compact) {
        CompactRow(
            background = colors.surface,
            disc = colors.accentSoft,
            discIcon = R.drawable.ic_widget_plus,
            discTint = colors.accentText,
            title = title,
            titleColor = colors.onSurface,
            subtitle = tr("Toca para crear una", "Tap to create one", "Touche pour en créer une", "Tippe, um einen zu erstellen", "Tocca per crearne una", "タップして作成"),
            subtitleColor = colors.onSurfaceSoft,
            onClick = add,
        )
        return
    }
    Column(modifier = GlanceModifier.widgetRoot(colors.surface).clickable(add).padding(start = 14.dp, top = 12.dp, end = 10.dp, bottom = 14.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.widget_orbit_small),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.accent),
                modifier = GlanceModifier.size(40.dp),
            )
            Spacer(GlanceModifier.defaultWeight())
            VoiceButton(colors, voice)
        }
        VSpace(8.dp)
        Label(title, colors.onSurface, 15.sp, bold = true)
        Label(
            tr("Crea la primera en segundos", "Create your first one in seconds", "Crée la première en quelques secondes", "Erstelle den ersten in Sekunden", "Crea la prima in pochi secondi", "数秒で最初のアラームを作成"),
            colors.onSurfaceSoft, 12.sp, maxLines = 2,
        )
        Spacer(GlanceModifier.defaultWeight())
        PillButton(
            text = tr("Nueva alarma", "New alarm", "Nouvelle alarme", "Neuer Wecker", "Nuova sveglia", "新しいアラーム"),
            background = colors.accent,
            content = colors.onAccent,
            onClick = add,
            modifier = GlanceModifier.fillMaxWidth(),
            icon = R.drawable.ic_widget_plus,
        )
    }
}

/** Micrófono «Avísame por voz»: abre el dictado con el bocadillo de ejemplo, sin abrir la app. */
@Composable
private fun VoiceButton(colors: WidgetColors, onClick: Action) {
    // En el widget más estrecho (2 columnas) el micrófono se encoge un poco para que quepa junto al «+».
    val narrow = LocalSize.current.width < 160.dp
    RoundIconButton(
        size = if (narrow) 38.dp else 44.dp,
        iconSize = if (narrow) 19.dp else 22.dp,
        icon = R.drawable.ic_widget_mic,
        description = tr("Avísame por voz", "Voice reminder", "Rappel vocal", "Sprach-Erinnerung", "Promemoria vocale", "音声リマインダー"),
        background = colors.accentSoft,
        tint = colors.accentText,
        onClick = onClick,
    )
}

/** Tamaño 2 × 1: disco con icono y dos líneas de texto. */
@Composable
private fun CompactRow(
    background: ColorProvider,
    disc: ColorProvider,
    discIcon: Int,
    discTint: ColorProvider,
    title: String,
    titleColor: ColorProvider,
    subtitle: String,
    subtitleColor: ColorProvider,
    onClick: Action,
) {
    Row(
        modifier = GlanceModifier.widgetRoot(background).clickable(onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier.size(44.dp).cornerRadius(22.dp).background(disc),
            contentAlignment = Alignment.Center,
        ) {
            WidgetIcon(discIcon, discTint, 22.dp)
        }
        HSpace(10.dp)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Label(title, titleColor, 24.sp, bold = true)
            Label(subtitle, subtitleColor, 12.sp)
        }
    }
}

/** Las tres esferas en órbita del botón STOP, asomando por la esquina inferior derecha. */
@Composable
private fun Orbit(tint: ColorProvider) {
    Image(
        provider = ImageProvider(R.drawable.widget_orbit),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = GlanceModifier.size(100.dp),
    )
}
