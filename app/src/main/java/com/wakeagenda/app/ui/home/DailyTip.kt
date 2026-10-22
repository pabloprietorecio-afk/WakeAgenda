package com.wakeagenda.app.ui.home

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
        PlaceKind.CAFE -> "Hoy toca un café o una pastelería"
        PlaceKind.CULTURE -> "Hoy toca un poco de cultura"
        PlaceKind.NATURE -> "Hoy toca aire libre"
        PlaceKind.RESTAURANT -> "Hoy toca comer algo rico"
        PlaceKind.LEISURE -> "Hoy toca un plan de ocio"
        PlaceKind.GETAWAY -> "Hoy toca pensar en una escapada"
        PlaceKind.WELLNESS -> "Hoy toca cuidarte"
        PlaceKind.GIFTS -> "Hoy toca un detalle especial"
        PlaceKind.NIGHTLIFE -> "Hoy toca salir de copas"
    }

    const val INFO = "Cada día te propongo un plan distinto para tu tiempo libre: un café, un museo, un paseo, " +
        "una buena comida, cine, una escapada o un rato para cuidarte. Busco sitios reales cerca de donde estás (si das permiso de ubicación) o, si no, " +
        "del centro de la ciudad que has elegido en «Más → Mi ciudad». Pulsa «Otra» para ver otra idea y «Cómo llegar» para abrirla en tu mapa."

    fun distanceText(meters: Int): String =
        if (meters < 1000) "a $meters m" else "a ${"%.1f".format(java.util.Locale.forLanguageTag("es-ES"), meters / 1000.0)} km"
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
                        description = "¿Qué es la sugerencia del día?",
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Sugerencia del día", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (showInfo) {
                    Spacer(Modifier.height(8.dp))
                    if (ready == null) {
                        Text(DailyTip.INFO, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    } else if (info == null) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    } else {
                        Text(info!!.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        if (info!!.source.isNotBlank()) Text("Fuente: ${info!!.source}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                when (state) {
                    TipState.Loading -> CircularProgressIndicator()
                    TipState.NoCity -> Message("Elige tu ciudad en «Más → Mi ciudad» y te sugeriré planes cerca de ti.")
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
                        val where = listOf(state.place.address, if (state.fromGps) "${DailyTip.distanceText(state.place.distanceMeters)} de ti" else "${DailyTip.distanceText(state.place.distanceMeters)} del centro de ${state.city}")
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        Text(where, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BigButton(
                                text = "Cómo llegar",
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
                            BigButton("Otra", onAnother, Modifier.weight(1f), ButtonStyle.Soft, Icons.Rounded.Refresh, compact = true)
                        }
                        BigButton("Cerrar", onDismiss, Modifier.weight(1f), ButtonStyle.Orange, compact = true)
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
