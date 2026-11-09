package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.weather.NearbyPlace
import com.wakeagenda.app.ui.components.InfoBadge
import com.wakeagenda.app.weather.PlaceInfo
import com.wakeagenda.app.weather.PlaceKind
import java.time.LocalDate

/** Elige qué tipo de plan se sugiere cada día. Todo puro: la misma fecha da siempre la misma sugerencia. */
object DailyTip {
    private val rotation = listOf(
        PlaceKind.CAFE, PlaceKind.CULTURE, PlaceKind.NATURE, PlaceKind.RESTAURANT,
        PlaceKind.LEISURE, PlaceKind.GETAWAY, PlaceKind.WELLNESS,
    )

    /** [shift] avanza por la rotación al pulsar «Otra sugerencia». */
    fun kindFor(date: LocalDate, shift: Int = 0): PlaceKind =
        rotation[Math.floorMod(date.dayOfWeek.value - 1 + shift, rotation.size)]

    /** Cuál de los [count] lugares cercanos se propone hoy. */
    fun pickIndex(date: LocalDate, shift: Int, count: Int): Int =
        if (count <= 0) 0 else Math.floorMod(date.toEpochDay() + shift, count.toLong()).toInt()

    fun headline(kind: PlaceKind): String = when (kind) {
        PlaceKind.CAFE -> tr(
            "Hoy toca un café o una pastelería",
            "Time for a coffee or a pastry",
            "C’est l’heure d’un café ou d’une pâtisserie",
            "Zeit für einen Kaffee oder ein Gebäck",
            "È ora di un caffè o di un dolce",
            "コーヒーやスイーツの時間",
        )
        PlaceKind.CULTURE -> tr(
            "Hoy toca un poco de cultura",
            "Time for a bit of culture",
            "C’est l’heure d’un peu de culture",
            "Zeit für ein bisschen Kultur",
            "È ora di un po’ di cultura",
            "ちょっと文化に触れる時間",
        )
        PlaceKind.NATURE -> tr(
            "Hoy toca aire libre",
            "Time for some fresh air",
            "C’est l’heure de prendre l’air",
            "Zeit für frische Luft",
            "È ora di prendere una boccata d’aria",
            "外の空気を吸う時間",
        )
        PlaceKind.RESTAURANT -> tr(
            "Hoy toca comer algo rico",
            "Time for something tasty to eat",
            "C’est l’heure de manger quelque chose de bon",
            "Zeit für etwas Leckeres zu essen",
            "È ora di mangiare qualcosa di buono",
            "おいしいものを食べる時間",
        )
        PlaceKind.LEISURE -> tr(
            "Hoy toca un plan de ocio",
            "Time for a leisure plan",
            "C’est l’heure d’un plan loisirs",
            "Zeit für einen Freizeitplan",
            "È ora di un piano per il tempo libero",
            "レジャーの時間",
        )
        PlaceKind.GETAWAY -> tr(
            "Hoy toca pensar en una escapada",
            "Time to think about a getaway",
            "C’est l’heure de penser à une escapade",
            "Zeit, an einen Kurztrip zu denken",
            "È ora di pensare a una gita fuori porta",
            "小旅行を考える時間",
        )
        PlaceKind.WELLNESS -> tr(
            "Hoy toca cuidarte",
            "Time to look after yourself",
            "C’est l’heure de prendre soin de toi",
            "Zeit, dir etwas Gutes zu tun",
            "È ora di prenderti cura di te",
            "自分をいたわる時間",
        )
        PlaceKind.GIFTS -> tr(
            "Hoy toca un detalle especial",
            "Time for a special gesture",
            "C’est l’heure d’un geste spécial",
            "Zeit für eine besondere Geste",
            "È ora di un gesto speciale",
            "特別な気持ちを伝える時間",
        )
        PlaceKind.NIGHTLIFE -> tr(
            "Hoy toca salir de copas",
            "Time to go out for drinks",
            "C’est l’heure de sortir prendre un verre",
            "Zeit, etwas trinken zu gehen",
            "È ora di uscire a bere qualcosa",
            "飲みに出かける時間",
        )
    }

    val INFO: String get() = tr(
        "Cada día te propongo un plan distinto para tu tiempo libre: un café, un museo, un paseo, " +
            "una buena comida, cine, una escapada o un rato para cuidarte. Busco sitios reales cerca de donde estás (si das permiso de ubicación) o, si no, " +
            "del centro de tu ciudad (se detecta sola o la eliges en «Más → Mi ciudad»). Pulsa «Otra» para ver otra idea y «Cómo llegar» para abrirla en tu mapa.",
        "Every day I suggest a different plan for your free time: a coffee, a museum, a walk, " +
            "a good meal, a movie, a getaway or some time to look after yourself. I look for real places near where you are (if you allow location) or, if not, " +
            "from the center of your city (detected automatically or chosen in “More → My city”). Tap “Another” for a different idea and “Directions” to open it in your map.",
        "Chaque jour, je te propose un plan différent pour ton temps libre : un café, un musée, une balade, " +
            "un bon repas, un film, une escapade ou un moment pour prendre soin de toi. Je cherche de vrais lieux près de l’endroit où tu es (si tu autorises la localisation) ou, sinon, " +
            "depuis le centre de ta ville (détectée automatiquement ou choisie dans « Plus → Ma ville »). Touche « Une autre » pour voir une autre idée et « Itinéraire » pour l’ouvrir dans ta carte.",
        "Jeden Tag schlage ich dir einen anderen Plan für deine Freizeit vor: einen Kaffee, ein Museum, einen Spaziergang, " +
            "ein gutes Essen, einen Film, einen Kurztrip oder etwas Zeit für dich. Ich suche echte Orte in deiner Nähe (wenn du den Standort erlaubst) oder, falls nicht, " +
            "vom Zentrum deiner Stadt aus (automatisch erkannt oder unter „Mehr → Meine Stadt“ gewählt). Tippe auf „Noch eine“ für eine andere Idee und auf „Route“, um sie in deiner Karte zu öffnen.",
        "Ogni giorno ti propongo un piano diverso per il tuo tempo libero: un caffè, un museo, una passeggiata, " +
            "un buon pasto, un film, una gita fuori porta o un momento per prenderti cura di te. Cerco luoghi reali vicino a dove ti trovi (se consenti la posizione) oppure, in caso contrario, " +
            "dal centro della tua città (rilevata automaticamente o scelta in «Altro → La mia città»). Tocca «Un’altra» per vedere un’altra idea e «Indicazioni» per aprirla nella tua mappa.",
        "毎日、自由な時間のための違ったプランを提案します：コーヒー、美術館、散歩、おいしい食事、映画、小旅行、自分をいたわる時間など。あなたの近くの実在する場所を探します（位置情報を許可した場合）。許可しない場合は、あなたの都市の中心から探します（自動で検出、または「その他 → 私の都市」で選択）。「別の案」で違うアイデアを、「経路」で地図アプリを開けます。",
    )

    fun distanceText(meters: Int): String =
        if (meters < 1000) tr(
            "a $meters m",
            "$meters m away",
            "à $meters m",
            "$meters m entfernt",
            "a $meters m",
            "${meters} m 先",
        ) else { val km = "%.1f".format(com.wakeagenda.app.i18n.appLocale(), meters / 1000.0); tr(
            "a $km km",
            "$km km away",
            "à $km km",
            "$km km entfernt",
            "a $km km",
            "${km} km 先",
        ) }
}

/** Abre una búsqueda de Google con el nombre y la dirección del sitio. */
fun openGoogleSearch(context: android.content.Context, name: String, address: String) {
    val q = Uri.encode(listOf(name, address).filter { it.isNotBlank() }.joinToString(" "))
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q&udm=50")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

sealed interface TipState {
    data object Loading : TipState
    data object NoCity : TipState
    data class Failed(val message: String) : TipState
    data class Ready(val kind: PlaceKind, val place: NearbyPlace, val city: String, val fromGps: Boolean = false) : TipState
}

@Composable
fun DailyTipDialog(
    state: TipState,
    loadInfo: suspend (NearbyPlace, PlaceKind) -> PlaceInfo,
    onAnother: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ready = state as? TipState.Ready
    var showInfo by remember(ready?.place) { mutableStateOf(false) }
    var info by remember(ready?.place) { mutableStateOf<PlaceInfo?>(null) }
    LaunchedEffect(showInfo, ready?.place) {
        if (showInfo && ready != null && info == null) info = loadInfo(ready.place, ready.kind)
    }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = Amber, modifier = Modifier.size(56.dp).align(Alignment.Center))
                    InfoBadge(
                        active = showInfo,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { showInfo = !showInfo },
                        description = tr(
                            "¿Qué es la sugerencia del día?",
                            "What is the idea of the day?",
                            "Quelle est l’idée du jour\u00A0?",
                            "Was ist die Idee des Tages?",
                            "Qual è l’idea del giorno?",
                            "今日のアイデアとは？",
                        ),
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(tr(
                    "Sugerencia del día",
                    "Idea of the day",
                    "Idée du jour",
                    "Idee des Tages",
                    "Idea del giorno",
                    "今日のアイデア",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (showInfo) {
                    Spacer(Modifier.height(8.dp))
                    if (ready == null) {
                        Text(DailyTip.INFO, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    } else if (info == null) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    } else {
                        Text(info!!.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        if (info!!.source.isNotBlank()) Text(tr(
                            "Fuente: ${info!!.source}",
                            "Source: ${info!!.source}",
                            "Source\u00A0: ${info!!.source}",
                            "Quelle: ${info!!.source}",
                            "Fonte: ${info!!.source}",
                            "出典：${info!!.source}",
                        ), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                when (state) {
                    TipState.Loading -> CircularProgressIndicator()
                    TipState.NoCity -> Message(tr(
                        "Permite la ubicación o elige tu ciudad en «Más → Mi ciudad» y te sugeriré planes cerca de ti.",
                        "Allow location or choose your city in “More → My city” and I will suggest plans near you.",
                        "Autorise la localisation ou choisis ta ville dans «\u00A0Plus → Ma ville\u00A0» et je te proposerai des plans près de chez toi.",
                        "Erlaube den Standortzugriff oder wähle deine Stadt unter „Mehr → Meine Stadt“, dann schlage ich dir Pläne in deiner Nähe vor.",
                        "Consenti la posizione o scegli la tua città in «Altro → La mia città» e ti suggerirò dei piani vicino a te.",
                        "位置情報を許可するか、「その他 → 私の都市」で都市を選ぶと、近くのプランを提案します。",
                    ))
                    is TipState.Failed -> Message(state.message)
                    is TipState.Ready -> {
                        Text(
                            DailyTip.headline(state.kind),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.place.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        val where = listOf(state.place.address, if (state.fromGps) tr(
                            "${DailyTip.distanceText(state.place.distanceMeters)} de ti",
                            "${DailyTip.distanceText(state.place.distanceMeters)} from you",
                            "${DailyTip.distanceText(state.place.distanceMeters)} de toi",
                            "${DailyTip.distanceText(state.place.distanceMeters)} von dir",
                            "${DailyTip.distanceText(state.place.distanceMeters)} da te",
                            "あなたから ${DailyTip.distanceText(state.place.distanceMeters)}",
                        ) else tr(
                            "${DailyTip.distanceText(state.place.distanceMeters)} del centro de ${state.city}",
                            "${DailyTip.distanceText(state.place.distanceMeters)} from the center of ${state.city}",
                            "${DailyTip.distanceText(state.place.distanceMeters)} du centre de ${state.city}",
                            "${DailyTip.distanceText(state.place.distanceMeters)} vom Zentrum von ${state.city}",
                            "${DailyTip.distanceText(state.place.distanceMeters)} dal centro di ${state.city}",
                            "${state.city}の中心から ${DailyTip.distanceText(state.place.distanceMeters)}",
                        ))
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        Text(where, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BigButton(
                                text = tr("Cómo llegar", "Directions", "Itinéraire", "Route", "Indicazioni", "経路"),
                                onClick = {
                                    val p = state.place
                                    val uri = Uri.parse("geo:${p.latitude},${p.longitude}?q=${p.latitude},${p.longitude}(${Uri.encode(p.name)})")
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                },
                                icon = Icons.Rounded.Map,
                                style = ButtonStyle.Blue,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            BigButton(
                                text = "Google",
                                onClick = { openGoogleSearch(context, state.place.name, state.place.address) },
                                icon = Icons.Rounded.Search,
                                style = ButtonStyle.Soft,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (state !is TipState.Loading) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state !is TipState.NoCity) {
                            BigButton(tr(
                                "Otra",
                                "Another",
                                "Une autre",
                                "Noch eine",
                                "Un’altra",
                                "別の案",
                            ), onAnother, Modifier.weight(1f), ButtonStyle.Soft, Icons.Rounded.Refresh, compact = true)
                        }
                        BigButton(tr(
                            "Cerrar",
                            "Close",
                            "Fermer",
                            "Schließen",
                            "Chiudi",
                            "閉じる",
                        ), onDismiss, Modifier.weight(1f), ButtonStyle.Orange, compact = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
