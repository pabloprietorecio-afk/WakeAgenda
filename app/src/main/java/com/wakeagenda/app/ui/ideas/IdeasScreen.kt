package com.wakeagenda.app.ui.ideas

import com.wakeagenda.app.i18n.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.wakeagenda.app.ui.components.scrollIndicator
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hotel
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.BigButton
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.tv.TvSelection
import com.wakeagenda.app.tv.TvResult
import com.wakeagenda.app.tv.TvProgram
import com.wakeagenda.app.tv.TvGuideService
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ads.NativeAdCard
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Cyan
import com.wakeagenda.app.ui.theme.CyanSoft
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.GreenSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.ui.theme.Pink
import com.wakeagenda.app.ui.theme.PinkSoft
import com.wakeagenda.app.ui.theme.Violet
import com.wakeagenda.app.ui.theme.VioletSoft
import com.wakeagenda.app.weather.NearbyPlace
import com.wakeagenda.app.weather.NearbyPlacesService
import com.wakeagenda.app.weather.NearbyResult
import com.wakeagenda.app.weather.NearbySource
import com.wakeagenda.app.ui.components.InfoBadge
import com.wakeagenda.app.weather.PlaceInfo
import com.wakeagenda.app.weather.PlaceInfoService
import com.wakeagenda.app.weather.PlaceKind
import com.wakeagenda.app.weather.PlaceService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

private class IdeaItem(val title: String, val text: String)

private enum class IdeaCategory(
    private val labelFn: () -> String,
    val icon: ImageVector,
    val kind: PlaceKind?,
    private val suggestionFn: () -> String,
    private val ideasFn: () -> List<IdeaItem>,
) {
    RESTAURANTS(
        { tr("Restaurantes", "Restaurants") }, Icons.Rounded.Restaurant, PlaceKind.RESTAURANT, { tr("restaurante", "restaurant") },
        { listOf(
            IdeaItem(tr("Cena sorpresa", "Surprise dinner"), tr("Reserva en su restaurante favorito y no se lo cuentes hasta llegar.", "Book their favorite restaurant and don't tell them until you arrive.")),
            IdeaItem(tr("Una cocina nueva", "A new cuisine"), tr("Prueba un país que nunca hayáis probado: japonés, etíope, peruano…", "Try a country's food you've never tried: Japanese, Ethiopian, Peruvian…")),
            IdeaItem(tr("Brunch de domingo", "Sunday brunch"), tr("Un plan tranquilo, con tiempo para charlar y sin prisas.", "A relaxed plan, with time to chat and no rush.")),
        ) },
    ),
    CAFES(
        { tr("Cafés y postres", "Cafés and desserts") }, Icons.Rounded.LocalCafe, PlaceKind.CAFE, { tr("café o pastelería", "café or bakery") },
        { listOf(
            IdeaItem(tr("Merienda tranquila", "Quiet afternoon snack"), tr("Un café, un buen trozo de tarta y esa charla pendiente.", "A coffee, a good slice of cake and that conversation you owe each other.")),
            IdeaItem(tr("Tarta de cumpleaños", "Birthday cake"), tr("Encárgala con su sabor preferido y añade una vela.", "Order it in their favorite flavor and add a candle.")),
            IdeaItem(tr("Ruta de chocolate", "Chocolate trail"), tr("Visita una chocolatería con encanto y comparte una taza espesa.", "Visit a charming chocolate shop and share a thick cup.")),
        ) },
    ),
    LEISURE(
        { tr("Planes de ocio", "Leisure plans") }, Icons.Rounded.Movie, PlaceKind.LEISURE, { tr("plan de ocio", "leisure plan") },
        { listOf(
            IdeaItem(tr("Noche de cine", "Movie night"), tr("Elige un estreno o una película de culto y no olvides las palomitas.", "Pick a new release or a cult classic and don't forget the popcorn.")),
            IdeaItem(tr("Bolos o juegos", "Bowling or games"), tr("Un plan divertido para grupos, con partida y picoteo.", "A fun plan for groups, with a game and snacks.")),
            IdeaItem(tr("Escape room", "Escape room"), tr("Un reto en equipo; perfecto para cumpleaños de amigos.", "A team challenge; perfect for friends' birthdays.")),
        ) },
    ),
    CULTURE(
        { tr("Cultura", "Culture") }, Icons.Rounded.Museum, PlaceKind.CULTURE, { tr("museo o galería", "museum or gallery") },
        { listOf(
            IdeaItem(tr("Exposición del mes", "Exhibition of the month"), tr("Mira qué exposición hay en tu ciudad y reserva entrada.", "See what exhibition is on in your city and book a ticket.")),
            IdeaItem(tr("Visita guiada", "Guided tour"), tr("Descubre tu propia ciudad con ojos de turista.", "Discover your own city through a tourist's eyes.")),
            IdeaItem(tr("Concierto o teatro", "Concert or theater"), tr("Un plan para hacer en pareja o con amigos que se recuerda.", "A memorable plan for a couple or friends.")),
        ) },
    ),
    NATURE(
        { tr("Naturaleza", "Nature") }, Icons.Rounded.Park, PlaceKind.NATURE, { tr("parque o zona verde", "park or green space") },
        { listOf(
            IdeaItem(tr("Picnic en el parque", "Picnic in the park"), tr("Una manta, algo rico y el móvil guardado en la mochila.", "A blanket, something tasty and your phone tucked away in the backpack.")),
            IdeaItem(tr("Paseo al atardecer", "Sunset walk"), tr("Treinta minutos andando bajan el ritmo del día.", "Thirty minutes of walking slows down the day.")),
            IdeaItem(tr("Ruta fácil", "Easy hike"), tr("Elige un sendero corto y apto para todos.", "Pick a short trail suitable for everyone.")),
        ) },
    ),
    WELLNESS(
        { tr("Bienestar", "Wellness") }, Icons.Rounded.Spa, PlaceKind.WELLNESS, { tr("spa o centro de bienestar", "spa or wellness center") },
        { listOf(
            IdeaItem(tr("Tarde de spa", "Spa afternoon"), tr("Circuito de agua y relax: un regalo que siempre acierta.", "A water circuit and relaxation: a gift that always hits the mark.")),
            IdeaItem(tr("Masaje en pareja", "Couples massage"), tr("Desconectar juntos también es celebrar.", "Switching off together is also a celebration.")),
            IdeaItem(tr("Clase de yoga", "Yoga class"), tr("Una sesión suave para empezar la semana con calma.", "A gentle session to start the week calmly.")),
        ) },
    ),
    GIFTS(
        { tr("Regalos y flores", "Gifts and flowers") }, Icons.Rounded.CardGiftcard, PlaceKind.GIFTS, { tr("tienda de regalos o floristería", "gift shop or florist") },
        { listOf(
            IdeaItem(tr("Ramo de flores", "Bouquet of flowers"), tr("Con su color preferido y una nota escrita a mano.", "In their favorite color with a handwritten note.")),
            IdeaItem(tr("Libro dedicado", "Inscribed book"), tr("Elige un título que le encaje y escribe unas líneas en la primera página.", "Pick a title that suits them and write a few lines on the first page.")),
            IdeaItem(tr("Álbum de recuerdos", "Memory album"), tr("Reúne fotos del año y prepara una pequeña presentación.", "Gather photos from the year and prepare a small presentation.")),
        ) },
    ),
    NIGHTLIFE(
        { tr("Fiesta y copas", "Party and drinks") }, Icons.Rounded.Nightlife, PlaceKind.NIGHTLIFE, { tr("bar o local de ocio nocturno", "bar or nightlife venue") },
        { listOf(
            IdeaItem(tr("Brindis con amigos", "Toast with friends"), tr("Reúne a los de siempre en un sitio con buena música.", "Gather the usual crowd somewhere with good music.")),
            IdeaItem(tr("Fiesta temática", "Theme party"), tr("Disfraces, música de una época y una tarta para soplar.", "Costumes, music from an era and a cake to blow candles on.")),
            IdeaItem(tr("Karaoke", "Karaoke"), tr("Cantar mal juntos es de los mejores planes.", "Singing badly together is one of the best plans.")),
        ) },
    ),
    GETAWAYS(
        { tr("Escapadas", "Getaways") }, Icons.Rounded.Hotel, PlaceKind.GETAWAY, { tr("alojamiento", "accommodation") },
        { listOf(
            IdeaItem(tr("Fin de semana fuera", "Weekend away"), tr("Una escapada corta sin grandes planes cambia el ánimo.", "A short getaway with no big plans lifts your mood.")),
            IdeaItem(tr("Hotel con encanto", "Charming hotel"), tr("Un detalle diferente para un aniversario.", "A different touch for an anniversary.")),
            IdeaItem(tr("Casa rural", "Country house"), tr("Naturaleza, chimenea y tiempo sin pantallas.", "Nature, a fireplace and time without screens.")),
        ) },
    ),
    TV(
        { tr("Televisión", "Television") }, Icons.Rounded.Tv, null, { tr("para ver hoy en la tele", "to watch on TV today") },
        { listOf(
            IdeaItem(tr("Noche de peli", "Movie night in"), tr("Manta, palomitas y una película elegida entre todos.", "Blanket, popcorn and a movie everyone picked.")),
            IdeaItem(tr("Serie para dos", "Series for two"), tr("Un capítulo cada noche: un plan sencillo que se espera con ganas.", "One episode a night: a simple plan you look forward to.")),
            IdeaItem(tr("Documental", "Documentary"), tr("Aprender algo nuevo sin salir del sofá.", "Learn something new without leaving the sofa.")),
        ) },
    );
    val label: String get() = labelFn()
    val suggestion: String get() = suggestionFn()
    val ideas: List<IdeaItem> get() = ideasFn()

    @Composable
    fun accent(): Color = when (this) {
        RESTAURANTS -> Orange
        CAFES -> Amber
        LEISURE -> Violet
        CULTURE -> Cyan
        NATURE -> Green
        WELLNESS -> Pink
        GIFTS -> Pink
        NIGHTLIFE -> Violet
        GETAWAYS -> Blue
        TV -> Blue
    }

    @Composable
    fun soft(): Color = when (this) {
        RESTAURANTS -> OrangeSoft
        CAFES -> AmberSoft
        LEISURE -> VioletSoft
        CULTURE -> CyanSoft
        NATURE -> GreenSoft
        WELLNESS -> PinkSoft
        GIFTS -> PinkSoft
        NIGHTLIFE -> VioletSoft
        GETAWAYS -> BlueSoft
        TV -> BlueSoft
    }
}

sealed interface SuggestState {
    data object Loading : SuggestState
    data class Message(val text: String) : SuggestState
    data class Result(
        val places: List<NearbyPlace>,
        val index: Int,
        val source: NearbySource,
        val googleFailed: Boolean,
    ) : SuggestState

    /** Programas y películas de hoy en la tele; [index] es el que se muestra. */
    data class Tv(val picks: List<TvProgram>, val index: Int) : SuggestState
}

@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val places: PlaceService,
    private val nearby: NearbyPlacesService,
    private val placeInfo: PlaceInfoService,
    private val tvGuide: TvGuideService,
) : ViewModel() {

    suspend fun describe(place: NearbyPlace, kind: PlaceKind): PlaceInfo = placeInfo.describe(place, kind)

    private val _states = MutableStateFlow<Map<String, SuggestState>>(emptyMap())
    val states: StateFlow<Map<String, SuggestState>> = _states.asStateFlow()

    val hasGoogleKey: Boolean get() = nearby.hasGoogleKey

    fun permissionDenied(category: String) = set(category, SuggestState.Message(tr("Necesito el permiso de ubicación para buscar cerca de ti.", "I need location permission to search near you.")))

    internal fun suggest(category: String, kind: PlaceKind) {
        set(category, SuggestState.Loading)
        viewModelScope.launch {
            val fix = places.currentLocation()
            if (fix == null) {
                set(category, SuggestState.Message(tr("No se pudo obtener tu ubicación. Activa la ubicación del móvil e inténtalo de nuevo.", "Could not get your location. Turn on your phone's location and try again.")))
                return@launch
            }
            when (val result = nearby.search(kind, fix.latitude, fix.longitude)) {
                is NearbyResult.Success -> set(category, SuggestState.Result(result.places, 0, result.source, result.googleFailed))
                NearbyResult.Empty -> set(category, SuggestState.Message(tr("No he encontrado sitios de este tipo cerca de ti.", "I couldn't find places of this type near you.")))
                is NearbyResult.NetworkError -> set(
                    category,
                    SuggestState.Message(
                        tr("No se pudo consultar. Comprueba tu conexión e inténtalo de nuevo.", "Could not search. Check your connection and try again.") +
                            if (result.detail.isBlank()) "" else "\n(${result.detail})",
                    ),
                )
            }
        }
    }

    fun next(category: String) {
        _states.update { map ->
            when (val current = map[category]) {
                is SuggestState.Result -> map + (category to current.copy(index = (current.index + 1) % current.places.size))
                is SuggestState.Tv -> map + (category to current.copy(index = (current.index + 1) % current.picks.size))
                else -> map
            }
        }
    }

    /** Qué ver hoy en la tele (no necesita ubicación ni permisos). */
    fun suggestTv(category: String) {
        set(category, SuggestState.Loading)
        viewModel_launch {
            when (val result = tvGuide.suggestions()) {
                is TvResult.Success -> set(category, SuggestState.Tv(result.picks, 0))
                TvResult.Empty -> set(category, SuggestState.Message(tr("Hoy no encuentro nada interesante en la tele. Prueba mañana.", "I can't find anything interesting on TV today. Try tomorrow.")))
                is TvResult.NetworkError -> set(
                    category,
                    SuggestState.Message(
                        tr("No he podido cargar la programación de TV. Comprueba tu conexión e inténtalo de nuevo.", "Could not load the TV schedule. Check your connection and try again.") +
                            if (result.detail.isBlank()) "" else "\n(${result.detail})",
                    ),
                )
            }
        }
    }

    private fun viewModel_launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun set(category: String, state: SuggestState) = _states.update { it + (category to state) }
}

@Composable
fun IdeasScreen(onOpenPremium: () -> Unit = {}, viewModel: IdeasViewModel = hiltViewModel(), adsViewModel: AdsViewModel = hiltViewModel()) {
    val adsEnabled by adsViewModel.adsEnabled.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val states by viewModel.states.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    // Categoría cuya sugerencia se muestra en la ventana emergente (null = ninguna).
    var popup by rememberSaveable { mutableStateOf<String?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val category = pending
        pending = null
        if (category != null) {
            val entry = IdeaCategory.entries.first { it.name == category }
            if (result.values.any { it }) entry.kind?.let { viewModel.suggest(category, it) } else viewModel.permissionDenied(category)
        }
    }

    fun suggest(category: IdeaCategory) {
        popup = category.name
        if (category == IdeaCategory.TV) {
            viewModel.suggestTv(category.name)
            return
        }
        val kind = category.kind ?: return
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.suggest(category.name, kind)
        } else {
            pending = category.name
            permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }

    val shown = IdeaCategory.entries.filter { filter == null || it.name == filter }

    val popupCategory = IdeaCategory.entries.firstOrNull { it.name == popup }
    val popupState = popup?.let { states[it] }
    if (popupCategory != null && popupState != null && popupState != SuggestState.Loading) {
        SuggestionPopup(
            category = popupCategory,
            state = popupState,
            hasGoogleKey = viewModel.hasGoogleKey,
            onNext = { viewModel.next(popupCategory.name) },
            loadInfo = viewModel::describe,
            onDismiss = { popup = null },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader(tr("Ideas", "Ideas"), tr("Regalos, celebraciones y planes cerca de ti", "Gifts, celebrations and plans near you"))

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(tr("Todas", "All"), Icons.Rounded.Explore, filter == null) { filter = null }
            IdeaCategory.entries.forEach { c ->
                FilterChip(c.label, c.icon, filter == c.name) { filter = c.name }
            }
        }
        Spacer(Modifier.height(14.dp))

        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).scrollIndicator(listState),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            itemsIndexed(shown, key = { _, c -> c.name }) { index, category ->
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    CategorySection(
                        category = category,
                        state = states[category.name],
                        onSuggest = { suggest(category) },
                    )
                    // Anuncio nativo entre las tarjetas (solo versión gratuita y con consentimiento).
                    if (index == 1 && adsEnabled && com.wakeagenda.app.ads.AdIds.nativeEnabled) NativeAdCard(onRemoveAds = onOpenPremium)
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) AmberSoft else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) Amber else MaterialTheme.colorScheme.outline),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (selected) Amber else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun CategorySection(
    category: IdeaCategory,
    state: SuggestState?,
    onSuggest: () -> Unit,
) {
    val accent = category.accent()
    val soft = category.soft()
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(category.icon, tint = accent, background = soft, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                category.label,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            SuggestButton(accent, loading = state is SuggestState.Loading, onClick = onSuggest)
        }

        category.ideas.forEach { idea ->
            SoftCard(container = soft, contentPadding = 14.dp) {
                Column {
                    Text(idea.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(idea.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        when (state) {
            null -> Unit
            SuggestState.Loading -> Text(if (category == IdeaCategory.TV) tr("Consultando la programación…", "Checking the schedule…") else tr("Buscando cerca de ti…", "Searching near you…"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // El resultado, el aviso o el error salen en una ventana emergente (ver IdeasScreen).
            is SuggestState.Message, is SuggestState.Result, is SuggestState.Tv -> Unit
        }
    }
}

/** La sugerencia (o el aviso/error) en una ventana emergente, con «Otra sugerencia» dentro y botón Cerrar. */
@Composable
private fun SuggestionPopup(
    category: IdeaCategory,
    state: SuggestState,
    hasGoogleKey: Boolean,
    onNext: () -> Unit,
    loadInfo: suspend (NearbyPlace, PlaceKind) -> PlaceInfo,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            when (state) {
                is SuggestState.Result -> ResultCard(category, state, hasGoogleKey, onNext, loadInfo)
                is SuggestState.Tv -> TvResultCard(category, state, onNext)
                is SuggestState.Message -> SoftCard(container = MaterialTheme.colorScheme.surface) {
                    Text(state.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                }
                SuggestState.Loading -> Unit
            }
            BigButton(tr("Cerrar", "Close"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
        }
    }
}

@Composable
private fun SuggestButton(accent: Color, loading: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(accent)
            .clickable(enabled = !loading, onClick = onClick)
            .heightIn48()
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Explore, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (loading) tr("Buscando…", "Searching…") else tr("Sugerir", "Suggest"), style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

private fun Modifier.heightIn48(): Modifier = this.height(48.dp)

@Composable
private fun ResultCard(category: IdeaCategory, state: SuggestState.Result, hasGoogleKey: Boolean,
    onNext: () -> Unit,
    loadInfo: suspend (NearbyPlace, PlaceKind) -> PlaceInfo,
) {
    val place = state.places[state.index]
    var showInfo by remember(place) { mutableStateOf(false) }
    var info by remember(place) { mutableStateOf<PlaceInfo?>(null) }
    LaunchedEffect(showInfo, place) {
        if (showInfo && info == null) info = loadInfo(place, category.kind ?: return@LaunchedEffect)
    }
    val context = LocalContext.current
    val accent = category.accent()
    SoftCard(container = MaterialTheme.colorScheme.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Sugerencia cerca de ti · ${category.suggestion}", "Suggestion near you · ${category.suggestion}"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                InfoBadge(
                    active = showInfo,
                    accent = accent,
                    onClick = { showInfo = !showInfo },
                    description = tr("¿Qué es este sitio?", "What is this place?"),
                )
            }
            Text(place.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            if (showInfo) {
                val loaded = info
                if (loaded == null) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else {
                    Text(loaded.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    if (loaded.source.isNotBlank()) {
                        Text(tr("Fuente: ${loaded.source}", "Source: ${loaded.source}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (place.address.isNotBlank()) {
                Text(place.address, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (place.rating != null) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                    Text(
                        " ${String.format(com.wakeagenda.app.i18n.appLocale(), "%.1f", place.rating)}" +
                            (place.ratingCount?.let { tr(" ($it opiniones)", " ($it reviews)") } ?: "") + " · ",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(distanceText(place.distanceMeters), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                when {
                    state.source == NearbySource.GOOGLE -> tr("Mejor valorados cerca de ti. Datos de Google.", "Top rated near you. Data from Google.")
                    state.googleFailed -> tr("Google no respondió; se muestran sitios cercanos de OpenStreetMap, sin valoraciones.", "Google did not respond; showing nearby places from OpenStreetMap, without ratings.")
                    hasGoogleKey -> tr("Sitios cercanos de OpenStreetMap, sin valoraciones.", "Nearby places from OpenStreetMap, without ratings.")
                    else -> tr("Ordenados por cercanía (datos de OpenStreetMap). Las valoraciones requieren activar Google Places.", "Sorted by distance (OpenStreetMap data). Ratings require enabling Google Places.")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(tr("Cómo llegar", "Directions"), Icons.Rounded.Directions, accent, Modifier.weight(1f)) {
                    val uri = Uri.parse("geo:${place.latitude},${place.longitude}?q=${place.latitude},${place.longitude}(${Uri.encode(place.name)})")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                ActionPill("Google", Icons.Rounded.Search, accent, Modifier.weight(1f)) {
                    com.wakeagenda.app.ui.home.openGoogleSearch(context, place.name, place.address)
                }
            }
            if (state.places.size > 1) {
                ActionPill(tr("Otra sugerencia", "Another suggestion"), Icons.Rounded.Refresh, accent, Modifier.fillMaxWidth(), onClick = onNext)
            }
        }
    }
}

@Composable
private fun TvResultCard(category: IdeaCategory, state: SuggestState.Tv, onNext: () -> Unit) {
    val p = state.picks[state.index]
    val accent = category.accent()
    val zone = java.time.ZoneId.systemDefault()
    val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    fun hour(sec: Long) = java.time.Instant.ofEpochSecond(sec).atZone(zone).format(fmt)
    SoftCard(container = MaterialTheme.colorScheme.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                tr("Hoy en la tele · ${TvSelection.genreLabel(p.genre)}", "On TV today · ${TvSelection.genreLabel(p.genre)}"),
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
            )
            Text(p.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${hour(p.startSec)} – ${hour(p.endSec)} · ${p.channel}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (p.description.isNotBlank()) {
                Text(
                    p.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                tr("Programación de TDTChannels; puede cambiar. Antena 3 y laSexta no están en esta guía.", "Schedule from TDTChannels; it may change. Antena 3 and laSexta are not in this guide."),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            if (state.picks.size > 1) {
                ActionPill(tr("Otra sugerencia", "Another suggestion"), Icons.Rounded.Refresh, accent, Modifier.fillMaxWidth(), onClick = onNext)
            }
        }
    }
}

@Composable
private fun ActionPill(text: String, icon: ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

private fun distanceText(meters: Int): String =
    if (meters < 1000) tr("a $meters m", "$meters m away") else { val km = String.format(com.wakeagenda.app.i18n.appLocale(), "%.1f", meters / 1000.0); tr("a $km km", "$km km away") }
