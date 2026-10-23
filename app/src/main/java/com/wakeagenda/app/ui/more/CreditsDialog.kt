package com.wakeagenda.app.ui.more

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard

private data class Credit(val title: String, val text: String, val links: List<Pair<String, String>>)

/** Fuentes cuya licencia exige mencionarlas (aviso de copyright / atribución). */
private val CREDITS: List<Credit> get() = listOf(
    Credit(
        "TDTChannels",
        tr("Lista de canales de TV y guía de programación.\n© 2023-2026 TDTChannels. Licencia Apache 2.0.", "TV channel list and programme guide.\n© 2023-2026 TDTChannels. Apache 2.0 licence."),
        listOf(
            "tdtchannels.com" to "https://www.tdtchannels.com/",
            tr("Código y licencia Apache 2.0", "Code and Apache 2.0 licence") to "https://github.com/LaQuay/TDTChannels",
            tr("Texto de la licencia", "Licence text") to "https://www.apache.org/licenses/LICENSE-2.0",
        ),
    ),
    Credit(
        "OpenStreetMap",
        tr("Datos de lugares © colaboradores de OpenStreetMap, disponibles bajo la licencia ODbL.", "Place data © OpenStreetMap contributors, available under the ODbL licence."),
        listOf("openstreetmap.org/copyright" to "https://www.openstreetmap.org/copyright"),
    ),
    Credit(
        "MET Norway",
        tr("Datos meteorológicos del Instituto Meteorológico de Noruega (MET Norway), bajo licencia CC BY 4.0.", "Weather data from the Norwegian Meteorological Institute (MET Norway), under the CC BY 4.0 licence."),
        listOf(
            "met.no" to "https://www.met.no/en",
            tr("Licencia CC BY 4.0", "CC BY 4.0 licence") to "https://creativecommons.org/licenses/by/4.0/",
        ),
    ),
    Credit(
        "WeatherAPI.com",
        tr("Datos meteorológicos de respaldo de WeatherAPI.com. La previsión es orientativa y no debe usarse como única base para decisiones de seguridad, navegación o emergencias.", "Backup weather data from WeatherAPI.com. The forecast is approximate and must not be the only basis for safety, navigation or emergency decisions."),
        listOf("weatherapi.com" to "https://www.weatherapi.com/"),
    ),
    Credit(
        "Wikipedia",
        tr("Los textos descriptivos de algunos lugares proceden de Wikipedia, disponibles bajo licencia CC BY-SA.", "Descriptive texts for some places come from Wikipedia, available under the CC BY-SA licence."),
        listOf(
            tr("Licencia CC BY-SA", "CC BY-SA licence") to "https://creativecommons.org/licenses/by-sa/4.0/",
            tr("Términos de uso de Wikimedia", "Wikimedia Terms of Use") to "https://foundation.wikimedia.org/wiki/Policy:Terms_of_Use",
        ),
    ),
)

@Composable
fun CreditsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Acerca de WakeAgenda", "About WakeAgenda"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(tr("Versión ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(
                    Modifier.heightIn(max = 420.dp).scrollWithBar(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(tr("Créditos y licencias", "Credits and licences"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    CREDITS.forEach { credit ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(credit.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(credit.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            credit.links.forEach { (label, url) ->
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                BigButton(tr("Cerrar", "Close"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}
