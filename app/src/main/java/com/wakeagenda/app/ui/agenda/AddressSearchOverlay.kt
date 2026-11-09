package com.wakeagenda.app.ui.agenda

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wakeagenda.app.ui.components.allSelected
import com.wakeagenda.app.ui.components.selectAllOnDoubleTap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.ads.BannerAd
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.DictationButton
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.weather.AddressKind
import com.wakeagenda.app.weather.AddressSource
import com.wakeagenda.app.weather.AddressSuggestion
import kotlinx.coroutines.delay
import java.text.Normalizer
import java.util.Locale

/** Letras mínimas para empezar a sugerir direcciones. */
internal const val MIN_ADDRESS_CHARS = 3

/** Pausa tras la última tecla antes de buscar (evita una petición por letra). */
internal const val ADDRESS_DEBOUNCE_MS = 350L

/** Estado de la ventana de búsqueda de direcciones. */
data class AddressSearchUi(
    val open: Boolean = false,
    val query: String = "",
    val results: List<AddressSuggestion> = emptyList(),
    val loading: Boolean = false,
    /** Ya terminó al menos una búsqueda del texto actual (para mostrar «sin coincidencias»). */
    val searched: Boolean = false,
    /** Texto al que corresponden [results] (si no coincide con [query], las sugerencias son de lo escrito antes). */
    val resultsFor: String = "",
    val offline: Boolean = false,
)

/**
 * Campo de ubicación del formulario: parece un campo de texto, pero al tocarlo abre la ventana de búsqueda
 * (donde de verdad se escribe), para que las sugerencias no queden tapadas por el teclado.
 */
@Composable
fun AddressFieldButton(value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val label = tr("Dirección", "Address", "Adresse", "Adresse", "Indirizzo", "住所")
    Row(
        modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Blue, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value.ifBlank {
                    tr(
                        "Calle, número y población",
                        "Street, number and town",
                        "Rue, numéro et ville",
                        "Straße, Hausnummer und Ort",
                        "Via, numero e città",
                        "番地、通り、市区町村",
                    )
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Ventana emergente anclada ARRIBA: campo grande, sugerencias en vivo y, al pie, la publicidad.
 * Ocupa justo el hueco que deja el teclado (la pantalla ya aplica imePadding), con un margen inferior para
 * que el anuncio nunca quede pegado a las teclas.
 */
@Composable
fun AddressSearchOverlay(
    ui: AddressSearchUi,
    showAds: Boolean,
    onQueryChange: (String) -> Unit,
    onPick: (AddressSuggestion) -> Unit,
    onAcceptTop: () -> Unit,
    onClose: () -> Unit,
    onUseGps: () -> Unit,
    onRemoveAds: () -> Unit,
) {
    BackHandler(enabled = ui.open, onBack = onClose)
    KeyboardResizesWhileOpen(ui.open)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = ui.open, enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
            )
        }
        AnimatedVisibility(
            visible = ui.open,
            enter = slideInVertically(tween(260)) { -it / 3 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(200)) { -it / 3 } + fadeOut(tween(160)),
        ) {
            SearchPanel(ui, showAds, onQueryChange, onPick, onAcceptTop, onClose, onUseGps, onRemoveAds)
        }
    }
}

@Composable
private fun SearchPanel(
    ui: AddressSearchUi,
    showAds: Boolean,
    onQueryChange: (String) -> Unit,
    onPick: (AddressSuggestion) -> Unit,
    onAcceptTop: () -> Unit,
    onClose: () -> Unit,
    onUseGps: () -> Unit,
    onRemoveAds: () -> Unit,
) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(ui.query, TextRange(ui.query.length)))
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    fun change(value: TextFieldValue) {
        field = value
        if (value.text != ui.query) onQueryChange(value.text)
    }
    // Lo que había antes de pulsar el micro, para devolverlo si el dictado se cancela.
    var beforeDictation by remember { mutableStateOf<String?>(null) }

    val panelShape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
    Column(
        Modifier
            .fillMaxSize()
            // Hueco libre entre el pie de la ventana (anuncio) y el teclado.
            .padding(bottom = 20.dp)
            .shadow(16.dp, panelShape)
            .clip(panelShape)
            .background(MaterialTheme.colorScheme.surface)
            // Los toques dentro de la ventana no la cierran (no llegan al fondo oscuro de detrás).
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(56.dp)) {
                Icon(
                    Icons.Rounded.ArrowBack,
                    contentDescription = tr("Volver", "Back", "Retour", "Zurück", "Indietro", "戻る"),
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                tr("¿Dónde es?", "Where is it?", "C’est où ?", "Wo ist es?", "Dov’è?", "どこですか？"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        OutlinedTextField(
            value = field,
            onValueChange = ::change,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .focusRequester(focus)
                // Doble toque: todo el texto seleccionado, para borrarlo o sustituirlo de una vez.
                .selectAllOnDoubleTap { if (field.text.isNotEmpty()) field = field.allSelected() },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            textStyle = MaterialTheme.typography.titleMedium,
            placeholder = {
                Text(
                    tr(
                        "Ej.: Calle de Alcalá 45, Madrid",
                        "E.g. 10 Downing Street, London",
                        "Ex. : 45 rue de Rivoli, Paris",
                        "Z. B. Unter den Linden 5, Berlin",
                        "Es.: Via Roma 10, Milano",
                        "例：東京都千代田区丸の内 1-9-1",
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Blue, modifier = Modifier.size(28.dp)) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (field.text.isNotEmpty()) {
                        IconButton(onClick = { change(TextFieldValue("")) }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = tr("Borrar", "Clear", "Effacer", "Löschen", "Cancella", "クリア"),
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    // Al pulsar el micro se borra lo escrito y lo dictado lo sustituye: una dirección se dicta entera
                    // («Calle Nogal 8, Córdoba»). Si se cancela, vuelve lo que había.
                    DictationButton(
                        onStart = { beforeDictation = field.text; change(TextFieldValue("")) },
                        onResult = { spoken -> beforeDictation = null; change(TextFieldValue(spoken, TextRange(spoken.length))) },
                        onCancel = {
                            beforeDictation?.let { change(TextFieldValue(it, TextRange(it.length))) }
                            beforeDictation = null
                        },
                        size = 48.dp,
                    )
                    Spacer(Modifier.width(4.dp))
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onAcceptTop() }),
        )
        Box(Modifier.fillMaxWidth().height(4.dp).padding(horizontal = 18.dp)) {
            if (ui.loading) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = Blue,
                    trackColor = BlueSoft,
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        val query = field.text.trim()
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (query.length < MIN_ADDRESS_CHARS) {
                item(key = "gps") {
                    ActionRow(
                        icon = Icons.Rounded.MyLocation,
                        title = tr(
                            "Usar mi ubicación actual",
                            "Use my current location",
                            "Utiliser ma position actuelle",
                            "Meinen aktuellen Standort verwenden",
                            "Usa la mia posizione attuale",
                            "現在地を使う",
                        ),
                        subtitle = tr("Con el GPS del móvil", "With your phone’s GPS", "Avec le GPS du téléphone", "Mit dem GPS des Handys", "Con il GPS del telefono", "スマホの GPS で"),
                        tint = Orange,
                        background = OrangeSoft,
                        onClick = onUseGps,
                    )
                }
                item(key = "hint") {
                    Text(
                        tr(
                            "Escribe la calle, el número y la población: las direcciones aparecerán aquí mientras escribes.",
                            "Type the street, number and town: matching addresses appear here as you type.",
                            "Saisis la rue, le numéro et la ville : les adresses apparaissent ici au fil de la saisie.",
                            "Gib Straße, Hausnummer und Ort ein: Passende Adressen erscheinen hier beim Tippen.",
                            "Scrivi via, numero e città: gli indirizzi compaiono qui mentre scrivi.",
                            "通り、番地、市区町村を入力してください。入力に合う住所がここに表示されます。",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                }
            } else {
                itemsIndexed(ui.results, key = { i, s -> "$i|${s.fullAddress}" }) { index, suggestion ->
                    SuggestionRow(
                        suggestion = suggestion,
                        query = query,
                        best = index == 0,
                        onClick = { onPick(suggestion) },
                        onRefine = { text, cursor -> change(TextFieldValue(text, TextRange(cursor))) },
                    )
                }
                if (ui.searched && !ui.loading && ui.results.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            if (ui.offline) tr(
                                "Sin conexión: no se pueden buscar direcciones. Puedes usar el texto tal cual.",
                                "No connection: addresses can’t be searched. You can use the text as it is.",
                                "Pas de connexion : impossible de chercher des adresses. Tu peux utiliser le texte tel quel.",
                                "Keine Verbindung: Adressen können nicht gesucht werden. Du kannst den Text so verwenden.",
                                "Nessuna connessione: impossibile cercare indirizzi. Puoi usare il testo così com’è.",
                                "接続がないため住所を検索できません。入力したテキストをそのまま使えます。",
                            ) else tr(
                                "Sin coincidencias. Revisa la calle o añade la población.",
                                "No matches. Check the street or add the town.",
                                "Aucun résultat. Vérifie la rue ou ajoute la ville.",
                                "Keine Treffer. Prüfe die Straße oder füge den Ort hinzu.",
                                "Nessun risultato. Controlla la via o aggiungi la città.",
                                "一致するものがありません。通りを確認するか市区町村を追加してください。",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            if (query.isNotEmpty()) {
                item(key = "typed") {
                    ActionRow(
                        icon = Icons.Rounded.Check,
                        title = tr("Usar «%s» tal cual", "Use “%s” as typed", "Utiliser « %s » tel quel", "„%s“ so übernehmen", "Usa «%s» così com’è", "「%s」を入力どおりに使う")
                            .replace("%s", query),
                        subtitle = tr(
                            "Sin elegir ninguna sugerencia",
                            "Without picking a suggestion",
                            "Sans choisir de suggestion",
                            "Ohne einen Vorschlag zu wählen",
                            "Senza scegliere un suggerimento",
                            "候補を選ばずに",
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        background = MaterialTheme.colorScheme.surfaceVariant,
                        onClick = onClose,
                    )
                }
            }
            if (ui.results.any { it.source == AddressSource.OPENSTREETMAP } && query.length >= MIN_ADDRESS_CHARS) {
                item(key = "osm") {
                    Text(
                        tr("Direcciones: © colaboradores de OpenStreetMap", "Addresses: © OpenStreetMap contributors", "Adresses : © contributeurs d’OpenStreetMap", "Adressen: © OpenStreetMap-Mitwirkende", "Indirizzi: © collaboratori di OpenStreetMap", "住所：© OpenStreetMap contributors"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (showAds) AdFooter(onRemoveAds)
    }
}

/**
 * Mientras la ventana está abierta, el teclado ENCOGE la pantalla (adjustResize) en vez de desplazarla: así la
 * ventana y su anuncio quedan siempre por encima de las teclas. Al cerrarla se deja el modo que tenía la actividad.
 */
@Suppress("DEPRECATION")
@Composable
private fun KeyboardResizesWhileOpen(open: Boolean) {
    val context = LocalContext.current
    DisposableEffect(open) {
        var c: Context? = context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        val window = (c as? Activity)?.window
        if (!open || window == null) return@DisposableEffect onDispose { }
        val previous = window.attributes.softInputMode
        window.setSoftInputMode(
            (previous and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
        )
        onDispose { window.setSoftInputMode(previous) }
    }
}

/** Anuncio al pie de la ventana, separado de la lista por una línea y la etiqueta «Publicidad». */
@Composable
private fun AdFooter(onRemoveAds: () -> Unit) {
    var loaded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (loaded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Text(
                tr("Publicidad", "Advertisement", "Publicité", "Werbung", "Pubblicità", "広告"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
        }
        BannerAd(
            visible = loaded,
            onLoadedChange = { loaded = it },
            onRemoveAds = onRemoveAds,
            showRemoveLink = false,
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    background: Color,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = tint, background = background, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SuggestionRow(
    suggestion: AddressSuggestion,
    query: String,
    best: Boolean,
    onClick: () -> Unit,
    onRefine: (text: String, cursor: Int) -> Unit,
) {
    val poi = suggestion.kind == AddressKind.POI
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (best) BlueSoft else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            kindIcon(suggestion),
            tint = if (poi) Orange else Blue,
            background = if (best) MaterialTheme.colorScheme.surface else if (poi) OrangeSoft else BlueSoft,
            size = 44.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                highlight(suggestion.title, query, Blue),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (suggestion.subtitle.isNotBlank()) {
                Text(
                    suggestion.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (best) {
                Text(
                    tr("Más probable · tecla buscar", "Most likely · search key", "Le plus probable · touche rechercher", "Am wahrscheinlichsten · Suchtaste", "Più probabile · tasto cerca", "最も可能性が高い · 検索キー"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Blue,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        // Calle o población sin número: se pasa al campo para seguir escribiendo (el número, la calle…).
        if (suggestion.kind == AddressKind.STREET || suggestion.kind == AddressKind.CITY) {
            IconButton(
                onClick = {
                    val (text, cursor) = refineText(suggestion)
                    onRefine(text, cursor)
                },
                modifier = Modifier.size(52.dp),
            ) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = tr(
                        "Completar esta dirección",
                        "Complete this address",
                        "Compléter cette adresse",
                        "Diese Adresse ergänzen",
                        "Completa questo indirizzo",
                        "この住所を補完する",
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Texto para seguir escribiendo a partir de una sugerencia y dónde dejar el cursor.
 * Calle con población: «Calle de Alcalá |, Madrid» → el número que se teclee queda en su sitio.
 */
private fun refineText(s: AddressSuggestion): Pair<String, Int> = when {
    s.kind == AddressKind.STREET && s.city.isNotBlank() -> {
        val head = s.title + " "
        (head + ", " + s.city) to head.length
    }
    else -> {
        val text = s.title + ", "
        text to text.length
    }
}

private fun kindIcon(s: AddressSuggestion): ImageVector = when (s.kind) {
    AddressKind.ADDRESS -> Icons.Rounded.Place
    AddressKind.STREET -> Icons.Rounded.Map
    AddressKind.CITY -> Icons.Rounded.LocationCity
    AddressKind.POI -> when (s.poiType) {
        "restaurant", "fast_food", "bar", "pub", "food_court", "biergarten" -> Icons.Rounded.Restaurant
        "cafe", "bakery", "pastry" -> Icons.Rounded.LocalCafe
        "museum", "gallery", "arts_centre" -> Icons.Rounded.Museum
        "hotel", "hostel", "guest_house", "motel", "apartment" -> Icons.Rounded.Hotel
        "school", "university", "college", "kindergarten" -> Icons.Rounded.School
        "park", "garden", "nature_reserve" -> Icons.Rounded.Park
        "cinema", "theatre" -> Icons.Rounded.Movie
        "" -> Icons.Rounded.LocationOn
        else -> Icons.Rounded.Star
    }
}

/** Resalta en el título las palabras escritas (sin importar mayúsculas ni tildes). */
private fun highlight(text: String, query: String, color: Color): AnnotatedString {
    val folded = fold(text)
    // Si al quitar las tildes cambia la longitud no se puede casar posición a posición: se muestra tal cual.
    if (folded.length != text.length) return AnnotatedString(text)
    val tokens = fold(query).split(Regex("[\\s,.;]+")).filter { it.length >= 2 }.distinct()
    if (tokens.isEmpty()) return AnnotatedString(text)
    val marked = BooleanArray(text.length)
    tokens.forEach { token ->
        var from = folded.indexOf(token)
        while (from >= 0) {
            for (i in from until from + token.length) marked[i] = true
            from = folded.indexOf(token, from + token.length)
        }
    }
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val on = marked[i]
            var j = i
            while (j < text.length && marked[j] == on) j++
            if (on) {
                pushStyle(SpanStyle(color = color, fontWeight = FontWeight.ExtraBold))
                append(text.substring(i, j))
                pop()
            } else {
                append(text.substring(i, j))
            }
            i = j
        }
    }
}

private fun fold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT)
