package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.morning.RadioState
import com.wakeagenda.app.morning.RadioStation
import com.wakeagenda.app.morning.RadioStatus
import com.wakeagenda.app.morning.RadioEdition
import com.wakeagenda.app.morning.RadioEditions
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.vector.ImageVector
import com.wakeagenda.app.morning.RadioKind
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.wakeagenda.app.data.prefs.Favorites
import com.wakeagenda.app.ui.components.FavoriteStar
import com.wakeagenda.app.ui.theme.Amber

/**
 * Emisoras principales del país; [stations] null si aún no hay lista para esa zona.
 * [favorites] son los nombres de las emisoras marcadas con la estrella; salen también en una sección propia arriba.
 */
@Composable
fun RadioDialog(
    stations: List<RadioStation>?,
    state: RadioState,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    isPremium: Boolean = false,
    onGoPremium: () -> Unit = {},
) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Radio", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                RadioContent(stations, state, favorites, onToggleFavorite, onPlay, onStop, isPremium, onGoPremium = { onDismiss(); onGoPremium() })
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

/**
 * Vista de radio (búsqueda, favoritas y lista de emisoras), reutilizable dentro del diálogo
 * [RadioDialog] o embebida en una pantalla (pestaña «Ocio»).
 */
@Composable
fun RadioContent(
    stations: List<RadioStation>?,
    state: RadioState,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
    /** Premium: emisoras internacionales y las de cualquier otro país. */
    isPremium: Boolean = false,
    onGoPremium: () -> Unit = {},
) {
    val listScroll = rememberScrollState()
    val context = LocalContext.current
    // Edición local elegida en cada emisora (se vuelve a leer al cambiarla) y emisora cuya edición se está eligiendo.
    var editionTick by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf<RadioStation?>(null) }
    picking?.let { st ->
        EditionPickerDialog(
            station = st,
            current = RadioEditions.chosen(context, st),
            homeName = com.wakeagenda.app.data.prefs.storedHomeName(context),
            onPick = { edition ->
                RadioEditions.choose(context, st, edition)
                editionTick++
                picking = null
                // Elegir la edición ya la pone a sonar: un toque menos.
                onPlay(st)
            },
            onDismiss = { picking = null },
        )
    }
    @Composable
    fun StationItem(station: RadioStation, isFavorite: Boolean, play: (RadioStation) -> Unit) {
        @Suppress("UNUSED_VARIABLE") val tick = editionTick
        val hasEditions = RadioEditions.brandOf(station) != null
        StationRow(
            station = station,
            edition = if (hasEditions) RadioEditions.chosen(context, station) else null,
            hasEditions = hasEditions,
            state = state,
            isFavorite = isFavorite,
            onToggleFavorite = { onToggleFavorite(station.name) },
            onPlay = play,
            onStop = onStop,
            onPickEdition = { picking = station },
        )
    }
    // País de las emisoras: el de la lista recibida o, si no hay, el de la ciudad guardada (que se puede elegir aquí:
    // en cuanto se guarda, aparecen sus emisoras sin salir de la pantalla).
    val cityVm: com.wakeagenda.app.ui.more.MoreViewModel? =
        if (stations == null) androidx.hilt.navigation.compose.hiltViewModel() else null
    val home = cityVm?.homePlace?.collectAsStateWithLifecycle()?.value
    val ownList = stations ?: com.wakeagenda.app.morning.RadioStations.forCountry(home?.countryCode)
    // Otro país sin lista propia (Portugal, Reino Unido…): sus emisoras más escuchadas del directorio, con Premium.
    val otherCountry = if (ownList == null) home?.countryCode?.takeIf { it.isNotBlank() } else null
    val directory by androidx.compose.runtime.produceState<List<RadioStation>?>(null, otherCountry, isPremium) {
        value = if (otherCountry != null && isPremium) com.wakeagenda.app.morning.RadioDirectory.topStations(otherCountry) else null
    }
    val main: List<RadioStation> = ownList ?: directory.orEmpty()
    val countryCode = ownList?.firstOrNull()?.country ?: otherCountry
    val international = remember { com.wakeagenda.app.morning.RadioInternationalData.stations }
    var premiumHint by remember { mutableStateOf(false) }
    if (premiumHint) {
        com.wakeagenda.app.ui.components.PremiumHintDialog(
            title = tr("Emisoras internacionales", "International stations", "Stations internationales", "Internationale Sender", "Emittenti internazionali", "海外の放送局"),
            text = tr(
                "Las emisoras internacionales (Radio Exterior, Radio Francia Internacional, NPR, Portugal, México, Perú…) son una función Premium.",
                "International stations (Radio Exterior, RFI, NPR, Portugal, Mexico, Peru…) are a Premium feature.",
                "Les stations internationales (Radio Exterior, RFI, NPR, Portugal, Mexique, Pérou…) sont une fonction Premium.",
                "Internationale Sender (Radio Exterior, RFI, NPR, Portugal, Mexiko, Peru …) sind eine Premium-Funktion.",
                "Le emittenti internazionali (Radio Exterior, RFI, NPR, Portogallo, Messico, Perù…) sono una funzione Premium.",
                "海外の放送局（Radio Exterior、RFI、NPR、ポルトガル、メキシコ、ペルーなど）は Premium の機能です。",
            ),
            onGoPremium = { premiumHint = false; onGoPremium() },
            onDismiss = { premiumHint = false },
        )
    }
    // Las internacionales sin Premium no suenan: se explica qué son y se ofrece Premium.
    val playOrHint: (RadioStation) -> Unit = { st ->
        if (st.country == com.wakeagenda.app.morning.INTERNATIONAL && !isPremium) premiumHint = true else onPlay(st)
    }
    @Composable
    fun Item(station: RadioStation, isFavorite: Boolean) = StationItem(station, isFavorite, playOrHint)

    // Con la radio sonando: «Apagar en…» para dormirse escuchándola.
    if (state.status == RadioStatus.Playing || state.status == RadioStatus.Loading) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                state.station.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            SleepTimerButton()
        }
    }
    when {
        ownList != null -> Unit
        cityVm != null && (home == null || otherCountry == null) -> NoStationsPanel(home, cityVm)
        otherCountry != null && !isPremium -> OtherCountryPanel(otherCountry, cityVm, onGoPremium)
        otherCountry != null && directory == null -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp)
            Text(
                tr("Buscando emisoras de ", "Finding stations in ", "Recherche des stations de ", "Suche Sender in ", "Cerco emittenti di ", "放送局を検索中：") +
                    com.wakeagenda.app.morning.RadioDirectory.countryName(otherCountry) + "…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        otherCountry != null && directory.isNullOrEmpty() -> Text(
            tr(
                "No he podido cargar las emisoras de ese país. Comprueba tu conexión e inténtalo de nuevo.",
                "I couldn't load that country's stations. Check your connection and try again.",
                "Je n’ai pas pu charger les stations de ce pays. Vérifie ta connexion et réessaie.",
                "Die Sender dieses Landes konnten nicht geladen werden. Prüfe deine Verbindung und versuche es erneut.",
                "Non è stato possibile caricare le emittenti di quel paese. Controlla la connessione e riprova.",
                "その国の放送局を読み込めませんでした。接続を確認してもう一度お試しください。",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    var query by rememberSaveable { mutableStateOf("") }
    var mainOpen by rememberSaveable { mutableStateOf(false) }
    var intlOpen by rememberSaveable { mutableStateOf(false) }
    com.wakeagenda.app.ui.components.SearchField(query, { query = it }, tr(
        "Buscar una emisora",
        "Search for a station",
        "Rechercher une station",
        "Sender suchen",
        "Cerca un’emittente",
        "放送局を検索",
    ))
    fun matches(st: RadioStation) = com.wakeagenda.app.ui.components.matchesSearch(st.name + " " + st.tagline, query)
    val mainShown = main.filter(::matches)
    val intlShown = international.filter(::matches)
    val favoriteStations = if (query.isBlank()) Favorites.pick(main + international, favorites) { it.name } else emptyList()
    if (mainShown.isEmpty() && intlShown.isEmpty()) {
        Text(
            tr(
                "Ninguna emisora coincide con «${query.trim()}».",
                "No station matches “${query.trim()}”.",
                "Aucune station ne correspond à «\u00A0${query.trim()}\u00A0».",
                "Kein Sender passt zu „${query.trim()}“.",
                "Nessuna emittente corrisponde a «${query.trim()}».",
                "「${query.trim()}」に一致する放送局はありません。",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Column(
        Modifier.heightIn(max = 380.dp).scrollWithBar(listScroll),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (favoriteStations.isNotEmpty()) {
            RadioSectionTitle(tr("Favoritas", "Favorites", "Favorites", "Favoriten", "Preferite", "お気に入り"), favorite = true)
            favoriteStations.forEach { station -> Item(station, true) }
        }
        // Grupos plegables (plegados al abrir); al buscar se muestran abiertos con lo que coincide.
        val searching = query.isNotBlank()
        if (mainShown.isNotEmpty()) {
            com.wakeagenda.app.ui.components.CollapsibleGroupHeader(
                title = countryCode?.let {
                    tr("Emisoras de ", "Stations in ", "Stations de ", "Sender aus ", "Emittenti di ", "放送局：") +
                        com.wakeagenda.app.morning.RadioDirectory.countryName(it)
                } ?: tr("Todas las emisoras", "All stations", "Toutes les stations", "Alle Sender", "Tutte le emittenti", "すべての放送局"),
                subtitle = stationCount(mainShown.size),
                expanded = searching || mainOpen,
                icon = Icons.Rounded.Flag,
                onClick = { mainOpen = !mainOpen },
            )
            if (searching || mainOpen) mainShown.forEach { station -> Item(station, station.name in favorites) }
        }
        if (intlShown.isNotEmpty()) {
            com.wakeagenda.app.ui.components.CollapsibleGroupHeader(
                title = tr("Internacionales", "International", "Internationales", "International", "Internazionali", "海外"),
                subtitle = stationCount(intlShown.size) + if (isPremium) "" else " · Premium",
                expanded = searching || intlOpen,
                icon = Icons.Rounded.Public,
                onClick = { intlOpen = !intlOpen },
            )
            if (searching || intlOpen) intlShown.forEach { station -> Item(station, station.name in favorites) }
        }
    }
    Text(
        tr(
            "Toca una emisora para escucharla sin salir de la app. Toca la estrella para guardarla en Favoritas. En las que tienen edición local (SER, COPE, Onda Cero, RNE, esRadio), toca «Nacional» para elegir la de tu ciudad.",
            "Tap a station to listen without leaving the app. Tap the star to save it to Favorites. For stations with local editions (SER, COPE, Onda Cero, RNE, esRadio), tap “National” to choose your city’s.",
            "Touche une station pour l’écouter sans quitter l’appli. Touche l’étoile pour l’ajouter aux favoris. Pour les stations à éditions locales (SER, COPE, Onda Cero, RNE, esRadio), touche « Nationale » pour choisir celle de ta ville.",
            "Tippe auf einen Sender, um ihn zu hören, ohne die App zu verlassen. Tippe auf den Stern, um ihn zu den Favoriten hinzuzufügen. Bei Sendern mit Lokalausgaben (SER, COPE, Onda Cero, RNE, esRadio) tippe auf „National“, um die deiner Stadt zu wählen.",
            "Tocca un’emittente per ascoltarla senza uscire dall’app. Tocca la stella per salvarla tra i preferiti. Per le emittenti con edizioni locali (SER, COPE, Onda Cero, RNE, esRadio), tocca «Nazionale» per scegliere quella della tua città.",
            "放送局をタップすると、アプリを離れずに聴けます。星をタップするとお気に入りに保存されます。地方版のある局（SER、COPE、Onda Cero、RNE、esRadio）は「全国」をタップして、あなたの都市の版を選んでください。",
        ),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Otro país sin lista propia y sin Premium: qué ofrece Premium y, si no, cambiar de ciudad. */
@Composable
private fun OtherCountryPanel(countryCode: String, cityVm: com.wakeagenda.app.ui.more.MoreViewModel?, onGoPremium: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    if (picking && cityVm != null) {
        com.wakeagenda.app.ui.more.CityDialog(cityVm.homePlace.value?.name, cityVm) { picking = false }
    }
    val country = com.wakeagenda.app.morning.RadioDirectory.countryName(countryCode)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            tr(
                "Las emisoras de $country (las más escuchadas del país) son una función Premium.",
                "Stations from $country (the country's most listened to) are a Premium feature.",
                "Les stations de $country (les plus écoutées du pays) sont une fonction Premium.",
                "Sender aus $country (die meistgehörten des Landes) sind eine Premium-Funktion.",
                "Le emittenti di $country (le più ascoltate del paese) sono una funzione Premium.",
                "${country} の放送局（その国で最も聴かれている局）は Premium の機能です。",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BigButton(
            tr("Ver Premium", "See Premium", "Voir Premium", "Premium ansehen", "Vedi Premium", "Premium を見る"),
            onGoPremium, Modifier.fillMaxWidth(), ButtonStyle.Blue, Icons.Rounded.Star,
        )
        if (cityVm != null) {
            BigButton(
                tr("Cambiar mi ciudad", "Change my city", "Changer de ville", "Stadt ändern", "Cambia città", "都市を変更"),
                { picking = true }, Modifier.fillMaxWidth(), ButtonStyle.Soft, Icons.Rounded.LocationCity, compact = true,
            )
        }
    }
}

@Composable
private fun RadioSectionTitle(title: String, favorite: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (favorite) {
            Icon(Icons.Rounded.Star, null, tint = Amber, modifier = Modifier.padding(end = 8.dp).size(26.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** Una emisora: tocar la fila la sintoniza o la para; la estrella de la derecha la marca como favorita. */
@Composable
private fun StationRow(
    station: RadioStation,
    edition: RadioEdition?,
    hasEditions: Boolean,
    state: RadioState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
    onPickEdition: () -> Unit,
) {
    // Suena con su edición local, si la tiene: «Cadena SER · Córdoba».
    val shownName = RadioEditions.displayName(station, edition)
    val current = state.station == shownName && state.status != RadioStatus.Idle && state.status != RadioStatus.Stopped
    val status = if (current) state.status else RadioStatus.Idle
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .clickable { if (current && status != RadioStatus.Error) onStop() else onPlay(station) }
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                when (status) {
                    RadioStatus.Loading -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    RadioStatus.Playing -> Icon(Icons.Rounded.Stop, tr(
                        "Parar ${station.name}",
                        "Stop ${station.name}",
                        "Arrêter ${station.name}",
                        "${station.name} stoppen",
                        "Ferma ${station.name}",
                        "${station.name} を停止",
                    ), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                    else -> Icon(Icons.Rounded.PlayArrow, tr(
                        "Escuchar ${station.name}",
                        "Listen to ${station.name}",
                        "Écouter ${station.name}",
                        "${station.name} hören",
                        "Ascolta ${station.name}",
                        "${station.name} を聴く",
                    ), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(station.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                val sub = when (status) {
                    RadioStatus.Playing -> tr("Sonando ahora", "Playing now", "En lecture maintenant", "Läuft gerade", "In riproduzione ora", "再生中")
                    RadioStatus.Loading -> tr("Conectando…", "Connecting…", "Connexion…", "Verbinde …", "Connessione…", "接続中…")
                    RadioStatus.Error -> state.message ?: tr(
                        "No se puede reproducir",
                        "Cannot play",
                        "Lecture impossible",
                        "Kann nicht abgespielt werden",
                        "Impossibile riprodurre",
                        "再生できません",
                    )
                    else -> station.tagline
                }
                Text(
                    sub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (status == RadioStatus.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasEditions) EditionChip(edition, onPickEdition)
            }
            Icon(
                kindIcon(station.kind), null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 6.dp).size(26.dp),
            )
        }
        FavoriteStar(isFavorite, station.name, onToggleFavorite)
    }
}

/** Icono según el tipo de cadena: música, información, tertulia, deporte, radio pública o clásica. */
private fun kindIcon(kind: RadioKind): ImageVector = when (kind) {
    RadioKind.Music -> Icons.Rounded.MusicNote
    RadioKind.News -> com.wakeagenda.app.ui.icons.NewsIcon
    RadioKind.Talk -> Icons.Rounded.Mic
    RadioKind.Sports -> Icons.Rounded.SportsSoccer
    RadioKind.Public -> Icons.Rounded.AccountBalance
    RadioKind.Classical -> Icons.Rounded.Piano
}

/**
 * Selector de edición bajo la emisora, con aspecto de desplegable: «📍 Nacional ▼» con borde y el triángulo ▼ en un
 * círculo azul, para que se vea que abre una lista (la de ediciones locales).
 */
@Composable
private fun EditionChip(edition: RadioEdition?, onClick: () -> Unit) {
    val blue = com.wakeagenda.app.ui.theme.Blue
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .padding(top = 6.dp)
            .clip(shape)
            .background(com.wakeagenda.app.ui.theme.BlueSoft)
            .border(1.5.dp, blue.copy(alpha = 0.55f), shape)
            .clickable(role = androidx.compose.ui.semantics.Role.DropdownList, onClick = onClick)
            .semantics {
                contentDescription = tr("Edición: ", "Edition: ", "Édition : ", "Ausgabe: ", "Edizione: ", "版：") + RadioEditions.label(edition) +
                    ". " + tr("Toca para elegir la edición local", "Tap to choose the local edition", "Touche pour choisir l’édition locale", "Tippe, um die Lokalausgabe zu wählen", "Tocca per scegliere l’edizione locale", "タップして地方版を選ぶ")
            }
            .heightIn(min = 44.dp)
            .padding(start = 10.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Place, contentDescription = null, tint = blue, modifier = Modifier.size(20.dp))
        Text(
            RadioEditions.label(edition),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(start = 6.dp, end = 8.dp),
        )
        com.wakeagenda.app.ui.components.DropdownBadge(blue, size = 30.dp)
    }
}

/** «79 emisoras». */
private fun stationCount(n: Int): String =
    if (n == 1) tr("1 emisora", "1 station", "1 station", "1 Sender", "1 emittente", "1 局")
    else tr("$n emisoras", "$n stations", "$n stations", "$n Sender", "$n emittenti", "${n} 局")

/**
 * Lista de ediciones de una emisora: la nacional, las que coinciden con tu ciudad («Cerca de ti») y todas las demás por
 * comunidad, con buscador. Elegir una la guarda para esa emisora y la pone a sonar.
 */
@Composable
private fun EditionPickerDialog(
    station: RadioStation,
    current: RadioEdition?,
    homeName: String?,
    onPick: (RadioEdition?) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = remember(station) { RadioEditions.editionsOf(station) }
    val nearby = remember(all, homeName) { RadioEditions.nearby(all, homeName) }
    var query by rememberSaveable { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(station.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    tr(
                        "Elige la edición: la local emite sus propios informativos y programas.",
                        "Choose the edition: the local one airs its own news and shows.",
                        "Choisis l’édition : la locale diffuse ses propres infos et émissions.",
                        "Wähle die Ausgabe: Die lokale sendet eigene Nachrichten und Sendungen.",
                        "Scegli l’edizione: quella locale trasmette notiziari e programmi propri.",
                        "版を選んでください：地方版は独自のニュースや番組を放送します。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                com.wakeagenda.app.ui.components.SearchField(query, { query = it }, tr(
                    "Buscar ciudad o comunidad",
                    "Search city or region",
                    "Rechercher une ville ou une région",
                    "Stadt oder Region suchen",
                    "Cerca città o regione",
                    "都市または地域を検索",
                ))
                val shown = all.filter { RadioEditions.matches(it, query) }
                androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (query.isBlank()) {
                        item { EditionRow(RadioEditions.label(null), null, current == null) { onPick(null) } }
                        if (nearby.isNotEmpty()) {
                            item { EditionSection(tr("Cerca de ti", "Near you", "Près de chez toi", "In deiner Nähe", "Vicino a te", "近く")) }
                            nearby.forEach { e -> item { EditionRow(e.name, e.region, current == e) { onPick(e) } } }
                        }
                    }
                    shown.groupBy { it.region }.forEach { (region, editions) ->
                        item { EditionSection(region) }
                        editions.forEach { e -> item { EditionRow(e.name, null, current == e) { onPick(e) } } }
                    }
                    if (shown.isEmpty()) {
                        item {
                            Text(
                                tr(
                                    "Ninguna edición coincide con «${query.trim()}».",
                                    "No edition matches “${query.trim()}”.",
                                    "Aucune édition ne correspond à «\u00A0${query.trim()}\u00A0».",
                                    "Keine Ausgabe passt zu „${query.trim()}“.",
                                    "Nessuna edizione corrisponde a «${query.trim()}».",
                                    "「${query.trim()}」に一致する版はありません。",
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                BigButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

@Composable
private fun EditionSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
    )
}

@Composable
private fun EditionRow(name: String, region: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) com.wakeagenda.app.ui.theme.BlueSoft else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (region != null) Text(region, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = com.wakeagenda.app.ui.theme.Blue, modifier = Modifier.size(26.dp))
    }
}

/**
 * Aviso cuando no hay emisoras: si aún no se sabe la ciudad, se invita a elegirla (o a usar el GPS) con un botón
 * grande que abre la misma ventana que «Ajustes → Mi ciudad».
 */
@Composable
private fun NoStationsPanel(home: com.wakeagenda.app.data.prefs.HomePlace?, cityVm: com.wakeagenda.app.ui.more.MoreViewModel) {
    var picking by remember { mutableStateOf(false) }
    if (picking) com.wakeagenda.app.ui.more.CityDialog(home?.name, cityVm) { picking = false }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (home == null) tr(
                "Aún no sé en qué país estás. Elige tu ciudad (o usa el GPS) y te muestro las emisoras de tu zona.",
                "I don't know which country you're in yet. Choose your city (or use GPS) and I'll show you the stations in your area.",
                "Je ne sais pas encore dans quel pays tu es. Choisis ta ville (ou utilise le GPS) et je te montre les stations de ta région.",
                "Ich weiß noch nicht, in welchem Land du bist. Wähle deine Stadt (oder nutze GPS), dann zeige ich dir die Sender deiner Gegend.",
                "Non so ancora in che paese sei. Scegli la tua città (o usa il GPS) e ti mostro le emittenti della tua zona.",
                "まだあなたの国がわかりません。都市を選ぶ（または GPS を使う）と、地域の放送局を表示します。",
            ) else tr(
                "Por ahora solo tengo emisoras de España, Francia, Alemania e Italia (tu ciudad: ${home.name}).",
                "For now I only have stations from Spain, France, Germany and Italy (your city: ${home.name}).",
                "Pour l’instant, je n’ai que des stations d’Espagne, de France, d’Allemagne et d’Italie (ta ville\u00A0: ${home.name}).",
                "Im Moment habe ich nur Sender aus Spanien, Frankreich, Deutschland und Italien (deine Stadt: ${home.name}).",
                "Per ora ho solo emittenti da Spagna, Francia, Germania e Italia (la tua città: ${home.name}).",
                "今のところ、スペイン、フランス、ドイツ、イタリアの放送局のみです（あなたの都市：${home.name}）。",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BigButton(
            text = if (home == null) tr("Elegir mi ciudad", "Choose my city", "Choisir ma ville", "Meine Stadt wählen", "Scegli la mia città", "都市を選ぶ")
            else tr("Cambiar mi ciudad", "Change my city", "Changer de ville", "Stadt ändern", "Cambia città", "都市を変更"),
            onClick = { picking = true },
            icon = Icons.Rounded.LocationCity,
            style = ButtonStyle.Blue,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
