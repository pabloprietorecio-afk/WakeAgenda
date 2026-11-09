package com.wakeagenda.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.ThemeMode

/** Lo que pinta «Pregunta del día». */
data class QuestionModel(val colors: WidgetColors, val question: DailyQuestion)

/**
 * Widget «Pregunta del día» (4 × 2 a 4 × 3 y más): una pregunta nueva cada día con tres respuestas que se contestan
 * en el propio widget. Al responder se marca la buena (y la elegida, si falló) y, en el tamaño grande, el tutor cuenta
 * algo del tema (de Wikipedia). «Más» abre el Trivial.
 */
class QuestionWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = load(context)
        provideContent {
            val version by WakeWidgets.version.collectAsState()
            val model by produceState(initial, version) { value = load(context) }
            QuestionContent(model)
        }
    }

    private fun load(context: Context): QuestionModel {
        val mode = runCatching { context.widgetDeps().userPrefs().themeMode.value }.getOrDefault(ThemeMode.SYSTEM)
        return QuestionModel(WidgetColors.forMode(mode), QuestionOfTheDay.current(context))
    }

    companion object {
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 200.dp)
    }
}

class QuestionWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuestionWidget()
}

@Composable
private fun QuestionContent(model: QuestionModel) {
    val context = LocalContext.current
    val c = model.colors
    val q = model.question
    val large = LocalSize.current.height >= 200.dp
    val trivia = actionStartActivity(WidgetLinks.open(context, WidgetLinks.TRIVIA))

    Column(modifier = GlanceModifier.widgetRoot(c.surface).padding(start = 14.dp, top = 8.dp, end = 8.dp, bottom = 14.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = GlanceModifier.size(32.dp).cornerRadius(16.dp).background(c.violetSoft),
                contentAlignment = Alignment.Center,
            ) {
                WidgetIcon(R.drawable.ic_widget_cap, c.violetText, 18.dp)
            }
            HSpace(10.dp)
            Label(
                tr("Pregunta del día", "Question of the day", "Question du jour", "Frage des Tages", "Domanda del giorno", "今日の問題"),
                c.onSurface, 13.sp, bold = true, modifier = GlanceModifier.defaultWeight(),
            )
            if (q.answered) {
                Label(
                    if (q.right) tr("¡Correcto!", "Correct!", "Bravo !", "Richtig!", "Esatto!", "正解！")
                    else tr("No esta vez", "Not this time", "Pas cette fois", "Diesmal nicht", "Non stavolta", "今回は残念"),
                    if (q.right) c.rightText else c.wrongText, 12.5.sp, bold = true,
                )
            }
            Box(
                modifier = GlanceModifier.height(44.dp).clickable(trivia).padding(start = 8.dp, end = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(tr("Más", "More", "Plus", "Mehr", "Altro", "もっと"), c.accentText, 13.sp, bold = true)
                    WidgetIcon(R.drawable.ic_widget_chevron, c.accentText, 16.dp)
                }
            }
        }
        Label(q.display, c.onSurface, 14.5.sp, bold = true, maxLines = if (large) 3 else 2, modifier = GlanceModifier.padding(end = 6.dp))
        Spacer(GlanceModifier.defaultWeight())
        Row(modifier = GlanceModifier.fillMaxWidth().height(46.dp).padding(end = 6.dp)) {
            q.options.take(3).forEachIndexed { index, option ->
                if (index > 0) HSpace(8.dp)
                val action = if (q.answered) trivia
                else actionRunCallback<AnswerQuestionAction>(actionParametersOf(AnswerQuestionAction.KEY_INDEX to index))
                AnswerButton(c, q, index, option, action, GlanceModifier.defaultWeight())
            }
        }
        if (large) {
            VSpace(10.dp)
            when {
                q.answered && q.tutor != null -> TutorCard(c, q.tutor)
                q.answered -> PillButton(
                    text = tr("Más preguntas en el Trivial", "More questions in Trivia", "Plus de questions dans le Quiz", "Mehr Fragen im Quiz", "Altre domande nel Quiz", "トリビアでもっと問題"),
                    background = c.accentSoft,
                    content = c.accentText,
                    onClick = trivia,
                    modifier = GlanceModifier.fillMaxWidth().padding(end = 6.dp),
                    icon = R.drawable.ic_widget_chevron,
                )
                else -> Label(
                    tr(
                        "Responde y el tutor te cuenta más",
                        "Answer and the tutor will tell you more",
                        "Réponds et le tuteur t’en dira plus",
                        "Antworte, dann erzählt dir der Tutor mehr",
                        "Rispondi e il tutor ti racconterà di più",
                        "答えるとチューターが詳しく教えてくれます",
                    ),
                    c.onSurfaceSoft, 12.sp,
                )
            }
        }
    }
}

@Composable
private fun AnswerButton(c: WidgetColors, q: DailyQuestion, index: Int, text: String, action: Action, modifier: GlanceModifier) {
    val right = q.answered && index == q.correctIndex
    val wrong = q.answered && index == q.picked && !right
    val background = when {
        right -> c.rightSoft
        wrong -> c.wrongSoft
        else -> c.tile
    }
    val content = when {
        right -> c.rightText
        wrong -> c.wrongText
        q.answered -> c.dim
        else -> c.onSurface
    }
    Box(
        modifier = modifier.height(46.dp).cornerRadius(14.dp).background(background).clickable(action).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Además del color, un icono: la buena y la fallada se distinguen también sin ver colores.
            if (right) {
                WidgetIcon(R.drawable.ic_widget_check, content, 14.dp)
                HSpace(4.dp)
            } else if (wrong) {
                WidgetIcon(R.drawable.ic_widget_close, content, 14.dp)
                HSpace(4.dp)
            }
            Label(text, content, 13.sp, bold = true, maxLines = 2, center = true)
        }
    }
}

@Composable
private fun TutorCard(c: WidgetColors, text: String) {
    Column(
        modifier = GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(c.violetSoft).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetIcon(R.drawable.ic_widget_cap, c.violetText, 14.dp)
            HSpace(6.dp)
            Label(
                tr("El tutor te cuenta", "The tutor says", "Le tuteur te raconte", "Der Tutor erzählt", "Il tutor racconta", "チューターより"),
                c.violetText, 12.sp, bold = true,
            )
        }
        VSpace(4.dp)
        Label(text, c.onSurface, 12.5.sp, maxLines = 3)
    }
}
