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
import androidx.glance.layout.ContentScale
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
        // Con el paisaje de la app de fondo, como «Mi día».
        val initial = WakeWidgets.load(context, withBackground = true)
        provideContent {
            // Cada repintado pedido por la app sube la versión: así un widget que sigue abierto vuelve a leer los datos.
            val version by WakeWidgets.version.collectAsState()
            val model by produceState(initial, version) { value = WakeWidgets.load(context, withBackground = true) }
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
    val voice = actionStartActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context))
    val add = actionStartActivity(WidgetLinks.open(context, WidgetLinks.NEW_ALARM))
    when {
        model.ringing -> Ringing(model.colors, compact, actionStartActivity(WidgetLinks.open(context, null)))
        compact -> CompactAlarm(model, voice, add)
        else -> SceneAlarm(model, voice, add)
    }
}

/**
 * 2 × 2 y mayores, con el estilo de «Mi día»: el paisaje de la app de fondo, la próxima alarma en una tarjeta (o «Sin
 * alarmas») y abajo, como protagonista, el botón grande «Háblame» con el micrófono, y al lado el «+» para crear una alarma.
 */
@Composable
private fun SceneAlarm(model: WidgetModel, voice: Action, add: Action) {
    val context = LocalContext.current
    val c = model.colors
    val alarm = model.plan.nextAlarm
    val large = LocalSize.current.height >= 150.dp
    val open = actionStartActivity(WidgetLinks.open(context, alarm?.let { WidgetLinks.alarm(it.alarmId) } ?: WidgetLinks.ALARMS))
    SceneRoot(model, open) {
        Column(modifier = GlanceModifier.fillMaxSize().padding(10.dp)) {
            // Tarjeta de la alarma: la hora en grande, qué día suena y su repetición.
            Column(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight().cornerRadius(18.dp).background(c.accentSoft)
                    .clickable(if (alarm != null) open else add).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WidgetIcon(R.drawable.ic_widget_alarm, c.accentText, 15.dp)
                    HSpace(5.dp)
                    Label(
                        alarm?.dayLabel ?: tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム"),
                        c.accentText, 12.sp, bold = true,
                    )
                }
                if (alarm != null) {
                    Label(alarm.time, c.onSurface, if (large) 40.sp else 32.sp, bold = true)
                    if (alarm.detail.isNotBlank()) Label(alarm.detail, c.onSurfaceSoft, 12.sp, maxLines = if (large) 2 else 1)
                } else {
                    Label(tr("Sin alarmas", "No alarms", "Aucune alarme", "Keine Wecker", "Nessuna sveglia", "アラームなし"), c.onSurface, if (large) 22.sp else 18.sp, bold = true)
                    Label(
                        tr("Dímelo: «despiértame a las 7»", "Just say: “wake me up at 7”", "Dis : «\u00A0réveille-moi à 7h\u00A0»", "Sag: „Weck mich um 7“", "Dimmi: «svegliami alle 7»", "「7時に起こして」と言ってね"),
                        c.onSurfaceSoft, 12.sp, maxLines = 2,
                    )
                }
            }
            VSpace(8.dp)
            // El micrófono manda: botón ancho y alto con texto; el «+», redondo y más discreto al lado.
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PillButton(
                    text = tr("Háblame", "Talk to me", "Parle-moi", "Sprich mit mir", "Parlami", "話しかけて"),
                    background = c.accent,
                    content = c.onAccent,
                    onClick = voice,
                    modifier = GlanceModifier.defaultWeight(),
                    icon = R.drawable.ic_widget_mic,
                    height = if (large) 52.dp else 46.dp,
                    iconSize = if (large) 24.dp else 21.dp,
                    textSize = if (large) 16.sp else 15.sp,
                )
                HSpace(8.dp)
                RoundIconButton(
                    icon = R.drawable.ic_widget_plus,
                    description = tr("Nueva alarma", "New alarm", "Nouvelle alarme", "Neuer Wecker", "Nuova sveglia", "新しいアラーム"),
                    background = c.surface,
                    tint = c.accentText,
                    onClick = add,
                    size = if (large) 52.dp else 46.dp,
                    iconSize = 22.dp,
                )
            }
        }
    }
}

/**
 * 2 × 1 (y 4 × 1): el micrófono grande a la izquierda, la próxima alarma al lado y, si cabe, el «+». Sobre el paisaje de
 * la app como los otros tamaños.
 */
@Composable
private fun CompactAlarm(model: WidgetModel, voice: Action, add: Action) {
    val context = LocalContext.current
    val c = model.colors
    val alarm = model.plan.nextAlarm
    val wide = LocalSize.current.width >= 200.dp
    val open = actionStartActivity(WidgetLinks.open(context, alarm?.let { WidgetLinks.alarm(it.alarmId) } ?: WidgetLinks.NEW_ALARM))
    SceneRoot(model, open) {
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                icon = R.drawable.ic_widget_mic,
                description = tr("Háblame", "Talk to me", "Parle-moi", "Sprich mit mir", "Parlami", "話しかけて"),
                background = c.accent,
                tint = c.onAccent,
                onClick = voice,
                size = 48.dp,
                iconSize = 24.dp,
            )
            HSpace(10.dp)
            Column(modifier = GlanceModifier.defaultWeight().clickable(open)) {
                if (alarm != null) {
                    Label(alarm.time, c.onSurface, 24.sp, bold = true)
                    Label(alarm.dayLabel, c.accentText, 12.sp, bold = true)
                } else {
                    Label(tr("Háblame", "Talk to me", "Parle-moi", "Sprich mit mir", "Parlami", "話しかけて"), c.onSurface, 18.sp, bold = true)
                    Label(tr("Sin alarmas", "No alarms", "Aucune alarme", "Keine Wecker", "Nessuna sveglia", "アラームなし"), c.onSurfaceSoft, 12.sp)
                }
            }
            if (wide) {
                HSpace(6.dp)
                RoundIconButton(
                    icon = R.drawable.ic_widget_plus,
                    description = tr("Nueva alarma", "New alarm", "Nouvelle alarme", "Neuer Wecker", "Nuova sveglia", "新しいアラーム"),
                    background = c.accentSoft,
                    tint = c.accentText,
                    onClick = add,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
            }
        }
    }
}

/** Raíz con el paisaje de la app (el mismo que «Mi día») detrás del contenido. */
@Composable
private fun SceneRoot(model: WidgetModel, onClick: Action, content: @Composable () -> Unit) {
    Box(modifier = GlanceModifier.widgetRoot(model.colors.surface).clickable(onClick)) {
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
