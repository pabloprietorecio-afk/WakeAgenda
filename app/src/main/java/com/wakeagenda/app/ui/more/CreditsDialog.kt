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
        tr(
            "Lista de canales de TV, guía de programación y emisiones de radio.\n© 2023-2026 TDTChannels. Licencia Apache 2.0.",
            "TV channel list, programme guide and radio streams.\n© 2023-2026 TDTChannels. Apache 2.0 licence.",
            "Liste des chaînes, guide des programmes et flux radio.\n© 2023-2026 TDTChannels. Licence Apache 2.0.",
            "TV-Senderliste, Programmführer und Radio-Streams.\n© 2023-2026 TDTChannels. Apache-2.0-Lizenz.",
            "Elenco dei canali TV, guida ai programmi e stream radio.\n© 2023-2026 TDTChannels. Licenza Apache 2.0.",
            "テレビのチャンネル一覧、番組表、ラジオの配信。\n© 2023-2026 TDTChannels。Apache 2.0 ライセンス。",
        ),
        listOf(
            "tdtchannels.com" to "https://www.tdtchannels.com/",
            tr(
                "Código y licencia Apache 2.0",
                "Code and Apache 2.0 licence",
                "Code et licence Apache 2.0",
                "Code und Apache-2.0-Lizenz",
                "Codice e licenza Apache 2.0",
                "コードと Apache 2.0 ライセンス",
            ) to "https://github.com/LaQuay/TDTChannels",
            tr(
                "Texto de la licencia",
                "Licence text",
                "Texte de la licence",
                "Lizenztext",
                "Testo della licenza",
                "ライセンス本文",
            ) to "https://www.apache.org/licenses/LICENSE-2.0",
        ),
    ),
    Credit(
        "OpenStreetMap",
        tr(
            "Datos de lugares © colaboradores de OpenStreetMap, disponibles bajo la licencia ODbL.",
            "Place data © OpenStreetMap contributors, available under the ODbL licence.",
            "Données des lieux © contributeurs d’OpenStreetMap, disponibles sous licence ODbL.",
            "Ortsdaten © OpenStreetMap-Mitwirkende, verfügbar unter der ODbL-Lizenz.",
            "Dati dei luoghi © collaboratori di OpenStreetMap, disponibili con licenza ODbL.",
            "場所のデータ © OpenStreetMap contributors（ODbL ライセンス）。",
        ),
        listOf("openstreetmap.org/copyright" to "https://www.openstreetmap.org/copyright"),
    ),
    Credit(
        "GeoNames",
        tr(
            "Población de ciudades y pueblos para elegir el paisaje de fondo. Licencia CC BY 4.0.",
            "Population of cities and towns used to pick the background scenery. CC BY 4.0 licence.",
            "Population des villes et villages pour choisir le paysage de fond. Licence CC BY 4.0.",
            "Einwohnerzahlen von Städten und Orten für die Hintergrundlandschaft. Lizenz CC BY 4.0.",
            "Popolazione di città e paesi per scegliere il paesaggio di sfondo. Licenza CC BY 4.0.",
            "背景の風景を選ぶために使う都市・町の人口。CC BY 4.0 ライセンス。",
        ),
        listOf(
            "geonames.org" to "https://www.geonames.org/",
            "CC BY 4.0" to "https://creativecommons.org/licenses/by/4.0/",
        ),
    ),
    Credit(
        "Natural Earth · Terrain Tiles",
        tr(
            "Costas (Natural Earth, dominio público) y relieve (Terrain Tiles de Mapzen en AWS Open Data, con datos de Copernicus EU-DEM, NOAA ETOPO1, USGS SRTM y GMTED2010, entre otros) para saber si estás junto al mar o en la montaña.",
            "Coastlines (Natural Earth, public domain) and relief (Mapzen Terrain Tiles on AWS Open Data, with Copernicus EU-DEM, NOAA ETOPO1, USGS SRTM and GMTED2010 data, among others) to tell whether you're by the sea or in the mountains.",
            "Côtes (Natural Earth, domaine public) et relief (Terrain Tiles de Mapzen sur AWS Open Data, avec des données Copernicus EU-DEM, NOAA ETOPO1, USGS SRTM et GMTED2010, entre autres) pour savoir si tu es au bord de la mer ou à la montagne.",
            "Küstenlinien (Natural Earth, gemeinfrei) und Relief (Mapzen Terrain Tiles auf AWS Open Data, u. a. mit Daten von Copernicus EU-DEM, NOAA ETOPO1, USGS SRTM und GMTED2010), um zu erkennen, ob du am Meer oder in den Bergen bist.",
            "Coste (Natural Earth, pubblico dominio) e rilievo (Terrain Tiles di Mapzen su AWS Open Data, con dati Copernicus EU-DEM, NOAA ETOPO1, USGS SRTM e GMTED2010, tra gli altri) per capire se sei al mare o in montagna.",
            "海岸線（Natural Earth、パブリックドメイン）と地形（AWS Open Data の Mapzen Terrain Tiles。Copernicus EU-DEM、NOAA ETOPO1、USGS SRTM、GMTED2010 などのデータを含む）を使い、海辺か山かを判断しています。",
        ),
        listOf(
            "naturalearthdata.com" to "https://www.naturalearthdata.com/",
            tr("Atribución del relieve", "Relief attribution", "Attribution du relief", "Quellen des Reliefs", "Attribuzione del rilievo", "地形データの帰属表示") to "https://github.com/tilezen/joerd/blob/master/docs/attribution.md",
        ),
    ),
    Credit(
        "Photon (komoot)",
        tr(
            "Sugerencias de direcciones mientras escribes, con datos de OpenStreetMap.",
            "Address suggestions as you type, with OpenStreetMap data.",
            "Suggestions d’adresses pendant la saisie, avec les données d’OpenStreetMap.",
            "Adressvorschläge beim Tippen, mit Daten von OpenStreetMap.",
            "Suggerimenti di indirizzi mentre scrivi, con dati di OpenStreetMap.",
            "入力中の住所候補（OpenStreetMap のデータ）。",
        ),
        listOf("photon.komoot.io" to "https://photon.komoot.io/"),
    ),
    Credit(
        "MET Norway",
        tr(
            "Datos meteorológicos del Instituto Meteorológico de Noruega (MET Norway), bajo licencia CC BY 4.0.",
            "Weather data from the Norwegian Meteorological Institute (MET Norway), under the CC BY 4.0 licence.",
            "Données météo de l’Institut météorologique norvégien (MET Norway), sous licence CC BY 4.0.",
            "Wetterdaten des Norwegischen Meteorologischen Instituts (MET Norway) unter der Lizenz CC BY 4.0.",
            "Dati meteo dell’Istituto meteorologico norvegese (MET Norway), con licenza CC BY 4.0.",
            "天気データはノルウェー気象研究所（MET Norway）提供、CC BY 4.0 ライセンス。",
        ),
        listOf(
            "met.no" to "https://www.met.no/en",
            tr(
                "Licencia CC BY 4.0",
                "CC BY 4.0 licence",
                "Licence CC BY 4.0",
                "Lizenz CC BY 4.0",
                "Licenza CC BY 4.0",
                "CC BY 4.0 ライセンス",
            ) to "https://creativecommons.org/licenses/by/4.0/",
        ),
    ),
    Credit(
        "WeatherAPI.com",
        tr(
            "Datos meteorológicos de respaldo de WeatherAPI.com. La previsión es orientativa y no debe usarse como única base para decisiones de seguridad, navegación o emergencias.",
            "Backup weather data from WeatherAPI.com. The forecast is approximate and must not be the only basis for safety, navigation or emergency decisions.",
            "Données météo de secours de WeatherAPI.com. Les prévisions sont approximatives et ne doivent pas être la seule base de décisions de sécurité, de navigation ou d’urgence.",
            "Ersatz-Wetterdaten von WeatherAPI.com. Die Vorhersage ist ungefähr und darf nicht die alleinige Grundlage für Sicherheits-, Navigations- oder Notfallentscheidungen sein.",
            "Dati meteo di riserva da WeatherAPI.com. Le previsioni sono approssimative e non devono essere l’unica base per decisioni di sicurezza, navigazione o emergenza.",
            "予備の天気データは WeatherAPI.com 提供。予報は目安であり、安全、航行、緊急時の判断の唯一の根拠にしないでください。",
        ),
        listOf("weatherapi.com" to "https://www.weatherapi.com/"),
    ),
    Credit(
        "Wikipedia",
        tr(
            "Los textos descriptivos de algunos lugares proceden de Wikipedia, disponibles bajo licencia CC BY-SA.",
            "Descriptive texts for some places come from Wikipedia, available under the CC BY-SA licence.",
            "Les textes descriptifs de certains lieux proviennent de Wikipédia, disponibles sous licence CC BY-SA.",
            "Beschreibende Texte zu manchen Orten stammen von Wikipedia und stehen unter der Lizenz CC BY-SA.",
            "I testi descrittivi di alcuni luoghi provengono da Wikipedia, disponibili con licenza CC BY-SA.",
            "一部の場所の説明文は Wikipedia のもので、CC BY-SA ライセンスで提供されています。",
        ),
        listOf(
            tr(
                "Licencia CC BY-SA",
                "CC BY-SA licence",
                "Licence CC BY-SA",
                "Lizenz CC BY-SA",
                "Licenza CC BY-SA",
                "CC BY-SA ライセンス",
            ) to "https://creativecommons.org/licenses/by-sa/4.0/",
            tr(
                "Términos de uso de Wikimedia",
                "Wikimedia Terms of Use",
                "Conditions d’utilisation de Wikimedia",
                "Wikimedia-Nutzungsbedingungen",
                "Condizioni d’uso di Wikimedia",
                "ウィキメディア利用規約",
            ) to "https://foundation.wikimedia.org/wiki/Policy:Terms_of_Use",
        ),
    ),
)

@Composable
fun CreditsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(
                    "Acerca de WakeAgenda",
                    "About WakeAgenda",
                    "À propos de WakeAgenda",
                    "Über WakeAgenda",
                    "Informazioni su WakeAgenda",
                    "WakeAgenda について",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(tr(
                    "Versión ${BuildConfig.VERSION_NAME}",
                    "Version ${BuildConfig.VERSION_NAME}",
                    "Version ${BuildConfig.VERSION_NAME}",
                    "Version ${BuildConfig.VERSION_NAME}",
                    "Versione ${BuildConfig.VERSION_NAME}",
                    "バージョン ${BuildConfig.VERSION_NAME}",
                ), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(
                    Modifier.heightIn(max = 420.dp).scrollWithBar(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(tr(
                        "Créditos y licencias",
                        "Credits and licences",
                        "Crédits et licences",
                        "Danksagungen und Lizenzen",
                        "Crediti e licenze",
                        "クレジットとライセンス",
                    ), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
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
                BigButton(tr(
                    "Cerrar",
                    "Close",
                    "Fermer",
                    "Schließen",
                    "Chiudi",
                    "閉じる",
                ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}
