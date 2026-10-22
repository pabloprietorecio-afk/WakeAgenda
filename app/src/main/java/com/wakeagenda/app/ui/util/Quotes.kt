package com.wakeagenda.app.ui.util

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.random.Random

/** Frases motivadoras de autoría propia o refranero popular (sin atribuciones a personas concretas). */
object Quotes {
    val all: List<String> = listOf(
        "Pequeños pasos, grandes cambios.",
        "Disciplina hoy, resultados mañana.",
        "Hoy es un gran día para empezar.",
        "Un buen día empieza con un buen despertar.",
        "Organiza tu tiempo y tu mente te lo agradecerá.",
        "Lo que haces hoy se nota mañana.",
        "Grandes planes hacen grandes días.",
        "Hoy también cuenta.",
        "Empieza donde estás, con lo que tienes.",
        "Cada mañana es una página en blanco.",
        "No hace falta ir rápido, hace falta no parar.",
        "Lo difícil de hoy será tu fuerza de mañana.",
        "Un paso pequeño sigue siendo un paso.",
        "La constancia vence al talento que no se entrena.",
        "Hazlo ahora; tu yo de esta noche te lo agradecerá.",
        "Lo importante no es empezar perfecto, sino empezar.",
        "Respira hondo: tienes todo el día por delante.",
        "Sé amable contigo; estás haciendo lo que puedes.",
        "Una buena rutina es un regalo que te haces cada día.",
        "Haz hoy algo que tu futuro yo agradezca.",
        "Lo que se repite cada día termina siendo quien eres.",
        "El mejor momento para empezar fue ayer; el segundo mejor es ahora.",
        "Mañana dependerá de lo que decidas en este momento.",
        "Sonríe: es gratis y cambia el ritmo del día.",
        "Con calma y con ganas se llega lejos.",
        "Menos excusas, más primeros pasos.",
        "Cuida tus hábitos y ellos cuidarán de ti.",
        "Cada día es una nueva oportunidad.",
        "Termina lo que empiezas, aunque sea despacio.",
        "El esfuerzo de hoy es el orgullo de mañana.",
        "No esperes el momento perfecto: créalo.",
        "Hoy puedes con más de lo que piensas.",
        "Un vaso de agua, un estiramiento, una sonrisa: ya has empezado bien.",
        "Dormir bien también es ser productivo.",
        "La energía se contagia: empieza tú.",
        "Dedica cinco minutos a lo que importa.",
        "Elige una cosa importante y hazla primero.",
        "Una cosa cada vez, y bien hecha.",
        "No compares tu capítulo uno con el capítulo veinte de otro.",
        "El progreso lento sigue siendo progreso.",
        "Tu ritmo es el correcto si no te detienes.",
        "Lo que hoy te cuesta, mañana te saldrá solo.",
        "Date permiso para descansar, pero no para rendirte.",
        "Hoy es un buen día para ser tu mejor versión.",
        "La suerte favorece a quien se prepara.",
        "Quien madruga con un propósito, gana el día.",
        "Haz que hoy cuente, aunque sea con algo pequeño.",
        "Si puedes soñarlo, puedes planificarlo.",
        "Un objetivo sin fecha es solo un deseo.",
        "Escribe tu plan: lo que se anota, se cumple más.",
        "Empieza por lo más fácil si lo difícil te frena.",
        "Cuando dudes, da un paso pequeño.",
        "No tienes que verlo todo; basta con dar el siguiente paso.",
        "Cada tarea hecha es una victoria.",
        "Tu atención es tu mayor tesoro: cuídala.",
        "Apaga el ruido, enciende tu foco.",
        "Hoy decides cómo quieres que sea el día.",
        "La actitud es lo único que cambia todo el paisaje.",
        "Agradece lo que tienes y ve a por lo que quieres.",
        "Sé la razón por la que alguien sonría hoy.",
        "Un abrazo a tiempo vale más que mil planes.",
        "Cuida a los tuyos; son tu mejor agenda.",
        "Lo bueno se hace esperar, pero merece la pena.",
        "Los grandes cambios empiezan con una decisión pequeña.",
        "Si algo te importa, encuentra un hueco; si no, una excusa.",
        "Tu futuro se construye con lo que haces hoy.",
        "Aprende algo nuevo hoy, aunque sea pequeño.",
        "Hoy es un buen día para llamar a alguien querido.",
        "El orden en la agenda es calma en la cabeza.",
        "Planifica la semana y respira el domingo.",
        "Lo urgente no siempre es lo importante.",
        "Hoy me muevo, hoy me cuido, hoy avanzo.",
        "Un paseo corto también es un buen plan.",
        "Estira, respira, empieza.",
        "Un desayuno tranquilo cambia el humor del día.",
        "Madruga con ilusión y el día te responderá igual.",
        "Cada alarma es una invitación a empezar de nuevo.",
        "Despertar es el primer logro del día.",
        "Levantarse ya es ganar la primera batalla.",
        "Que tu primer pensamiento sea: puedo hacerlo.",
        "El día es largo; empieza con buen pie.",
        "Hoy es tuyo; úsalo con cariño.",
        "Tú marcas el ritmo, no el reloj.",
        "Lo que hoy sembrares mañana lo cosecharás.",
        "Poco a poco se anda lejos.",
        "Paso a paso se llega al final del camino.",
        "No hay atajos hacia los lugares que merecen la pena.",
        "El que la sigue, la consigue.",
        "Más vale tarde que nunca, pero mejor ahora.",
        "A buen entendedor, pocas palabras bastan.",
        "Quien algo quiere, algo le cuesta.",
        "Del dicho al hecho hay un trecho: acórtalo hoy.",
        "No dejes para mañana lo que puedas hacer hoy.",
        "Lo que bien empieza, bien acaba.",
        "Cada cosa a su tiempo, y cada tiempo a su cosa.",
        "Al mal tiempo, buena cara.",
        "Después de la tormenta llega la calma.",
        "No hay mal que cien años dure.",
        "Nunca es tarde si la dicha es buena.",
        "El que siembra, recoge.",
        "Dar el primer paso ya es medio camino.",
        "Con paciencia y constancia, todo llega.",
        "Aprende de los tropiezos: son parte del camino.",
        "Equivocarse es aprender con ejemplos.",
        "Un error de hoy es la lección de mañana.",
        "Cae siete veces, levántate ocho.",
        "Cuando todo parezca cuesta arriba, recuerda por qué empezaste.",
        "No tienes que ser perfecto para ser valioso.",
        "Eres más capaz de lo que crees.",
        "Cree en ti; ya tienes lo necesario.",
        "Tu mejor versión se construye día a día.",
        "Un día a la vez es suficiente.",
        "Haz lo que puedas, con lo que tengas, donde estés.",
        "Rodéate de quien te impulsa.",
        "Celebra tus pequeños avances.",
        "Tómate un momento para ti: te lo mereces.",
        "Descansar también forma parte del plan.",
        "Respira, organiza, avanza.",
        "Haz una pausa, bebe agua, sigue.",
        "Mente tranquila, agenda ordenada.",
        "Prioriza lo que suma y suelta lo que pesa.",
        "Decir no a lo accesorio es decir sí a lo importante.",
        "Deja el móvil a un lado y mira el cielo un minuto.",
        "El tiempo bien usado es el mejor regalo.",
        "El tiempo no se recupera; úsalo con ganas.",
        "Cada minuto bien invertido te devuelve calma.",
        "Un recordatorio a tiempo evita muchas prisas.",
        "Hoy, un poco mejor que ayer.",
        "La mejor motivación es empezar.",
        "Los sueños necesitan despertadores.",
        "Sueña en grande, empieza en pequeño.",
        "Vive mejor, un día cada vez.",
        "Despierta, organiza, vive mejor.",
        "Buenos hábitos, buenos días.",
        "Haz que el día valga la pena.",
        "Que hoy tus planes se cumplan y tus sorpresas sean buenas.",
        "Lo mejor está por llegar; prepárate.",
        "Mira hacia delante: ahí está lo que quieres.",
        "El camino se hace al andar.",
        "Persigue lo que te hace sentir vivo.",
        "Atrévete a probar algo nuevo hoy.",
        "Que el miedo no decida por ti.",
        "Todo gran logro fue antes un pequeño intento.",
        "Hazlo con ganas o no lo hagas a medias.",
    )

    /** Orden distinto cada día, para que la secuencia no sea siempre la misma. */
    fun sequenceFor(date: LocalDate = LocalDate.now()): List<String> =
        all.distinct().shuffled(Random(date.toEpochDay()))
}

/**
 * Frase que cambia cada [intervalMs] mientras la app está en primer plano.
 * [offset] desplaza la secuencia para que dos frases en pantalla no coincidan.
 */
@Composable
fun rotatingQuote(offset: Int = 0, intervalMs: Long = 10_000L): String {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val sequence = remember { Quotes.sequenceFor() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(intervalMs)
                tick++
            }
        }
    }
    return sequence[Math.floorMod(tick + offset, sequence.size)]
}

/** Texto con la frase rotativa y fundido suave entre frases. */
@Composable
fun RotatingQuoteText(
    modifier: Modifier = Modifier,
    style: TextStyle,
    color: Color,
    offset: Int = 0,
    quoted: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    val quote = rotatingQuote(offset)
    Crossfade(
        targetState = quote,
        animationSpec = tween(800),
        modifier = modifier.animateContentSize(),
        label = "quoteFade",
    ) { text ->
        Text(if (quoted) "“$text”" else text, style = style, color = color, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
