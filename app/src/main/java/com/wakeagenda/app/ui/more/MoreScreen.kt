package com.wakeagenda.app.ui.more

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import com.wakeagenda.app.ui.components.BigChoiceRow
import com.wakeagenda.app.ui.theme.ThemeMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.data.prefs.HomePlace
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.ui.components.Avatar
import com.wakeagenda.app.ui.components.AvatarCatalog
import com.wakeagenda.app.ui.components.AvatarPhoto
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.weather.Place
import com.wakeagenda.app.weather.PlaceService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.LanguageChip
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ui.premium.findActivity
import com.wakeagenda.app.ui.components.restartInNewLanguage
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.WorkspacePremium
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class MoreViewModel @Inject constructor(
    private val prefs: UserPrefs,
    private val places: PlaceService,
    private val homeLocator: com.wakeagenda.app.weather.HomeLocator,
) : ViewModel() {
    val name = prefs.name
    fun setName(value: String) = prefs.setName(value)
    val themeMode = prefs.themeMode
    fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    val avatar = prefs.avatar
    fun setAvatar(value: String) = prefs.setAvatar(value)
    val homePlace = prefs.homePlace
    val morningVoice = prefs.morningVoice
    fun setMorningVoice(value: Boolean) = prefs.setMorningVoice(value)

    fun setHomePlace(place: Place) {
        prefs.setHomePlace(HomePlace(place.name, place.latitude, place.longitude, place.countryCode))
    }

    /** `true` si el usuario eligió su ciudad a mano; si no, se detecta sola con el GPS. */
    val homeIsManual: Boolean get() = prefs.homeIsManual

    /** Vuelve a la ciudad automática (GPS). */
    fun clearHomePlace() {
        prefs.setHomePlace(null)
        viewModelScope.launch { homeLocator.detect() }
    }
    suspend fun searchPlaces(query: String): List<Place> = places.search(query)

    /** Ciudad según el GPS; null si no hay ubicación o no se pudo averiguar el nombre. */
    suspend fun locate(): Place? {
        val fix = places.currentLocation() ?: return null
        return places.reverse(fix.latitude, fix.longitude)
    }
}

@Composable
fun MoreScreen(
    onOpenStats: () -> Unit = {},
    onOpenTrivia: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    viewModel: MoreViewModel = hiltViewModel(),
    adsViewModel: AdsViewModel = hiltViewModel(),
) {
    val isPremium by adsViewModel.isPremium.collectAsStateWithLifecycle()
    val privacyOptionsRequired by adsViewModel.privacyOptionsRequired.collectAsStateWithLifecycle()
    val name by viewModel.name.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    var pickingTheme by remember { mutableStateOf(false) }
    var showCredits by remember { mutableStateOf(false) }
    val avatar by viewModel.avatar.collectAsStateWithLifecycle()
    val homePlace by viewModel.homePlace.collectAsStateWithLifecycle()
    val morningVoice by viewModel.morningVoice.collectAsStateWithLifecycle()
    var pickingAvatar by remember { mutableStateOf(false) }
    var pickingCity by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    // Se vuelve a leer el permiso cada vez que la app regresa de los ajustes del sistema.
    var overlayEnabled by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { overlayEnabled = Settings.canDrawOverlays(context) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .scrollWithBar()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader(
            tr("Más", "More"),
            tr("Tu perfil y ajustes", "Your profile and settings"),
            trailing = { LanguageChip() },
        )

        SoftCard(onClick = { editing = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(
                    avatar = avatar,
                    size = 72.dp,
                    background = OrangeSoft,
                    modifier = Modifier.clickable { pickingAvatar = true },
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        name.ifBlank { tr("Tu nombre", "Your name") },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        tr("Toca el nombre para cambiarlo o la imagen para elegir otra", "Tap the name to change it, or the picture to choose another"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Rounded.Edit, contentDescription = tr("Editar nombre", "Edit name"), tint = Orange)
            }
        }

        SoftCard(contentPadding = 6.dp) {
            Column {
                MoreRow(
                    Icons.Rounded.WorkspacePremium, "WakeAgenda Premium",
                    value = if (isPremium) tr("Activo", "Active") else tr("Sin anuncios", "No ads"),
                    onClick = onOpenPremium,
                )
                if (privacyOptionsRequired) {
                    MoreRow(Icons.Rounded.PrivacyTip, tr("Privacidad y anuncios", "Privacy and ads")) {
                        context.findActivity()?.let(adsViewModel::showPrivacyOptions)
                    }
                }
                MoreRow(Icons.Rounded.EmojiEvents, tr("Estadísticas y nivel", "Stats and level"), onClick = onOpenStats)
                MoreRow(Icons.Rounded.SportsEsports, tr("Trivial", "Trivia"), onClick = onOpenTrivia)
                MoreRow(Icons.Rounded.CalendarMonth, tr("Importar calendario del móvil", "Import phone calendar")) { importing = true }
                MoreRow(
                    Icons.Rounded.LocationCity, tr("Mi ciudad", "My city"),
                    value = homePlace?.let { if (viewModel.homeIsManual) it.name else tr("${it.name} · automática", "${it.name} · automatic") } ?: tr("Sin elegir", "Not set"),
                ) { pickingCity = true }
                MoreRow(Icons.Rounded.Notifications, tr("Ajustes de notificaciones", "Notification settings")) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    MoreRow(Icons.Rounded.Fullscreen, tr("Alarma a pantalla completa", "Full-screen alarm")) {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:${context.packageName}"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                MoreRow(
                    Icons.Rounded.Fullscreen, tr("Ventana emergente", "Pop-up window"),
                    value = if (overlayEnabled) tr("Activada", "On") else tr("Desactivada", "Off"),
                ) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                MoreRow(
                    Icons.Rounded.RecordVoiceOver, tr("Voz del resumen y noticias", "Voice for summary and news"),
                    value = if (morningVoice) tr("Activada", "On") else tr("Desactivada", "Off"),
                ) { viewModel.setMorningVoice(!morningVoice) }
                MoreRow(
                    if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.MIDNIGHT) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    tr("Tema", "Theme"),
                    value = themeMode.label.substringBefore(" ("),
                ) { pickingTheme = true }
                MoreRow(
                    Icons.Rounded.Language, tr("Idioma", "Language"),
                    value = if (com.wakeagenda.app.i18n.isSpanish()) "Español" else "English",
                ) {
                    val language = com.wakeagenda.app.i18n.LanguageManager.current(context)
                    com.wakeagenda.app.i18n.LanguageManager.set(context, language.other())
                    context.findActivity()?.restartInNewLanguage()
                }
                MoreRow(Icons.Rounded.Info, tr("Acerca de", "About"), value = tr("Versión ${BuildConfig.VERSION_NAME}", "Version ${BuildConfig.VERSION_NAME}")) { showCredits = true }
            }
        }
        Spacer(Modifier.heightIn(min = 16.dp))
    }

    if (pickingAvatar) {
        AvatarPickerDialog(
            current = avatar,
            onPick = { viewModel.setAvatar(it); pickingAvatar = false },
            onClear = { viewModel.setAvatar(""); pickingAvatar = false },
            onDismiss = { pickingAvatar = false },
        )
    }

    if (importing) ImportCalendarDialog(onDismiss = { importing = false })

    if (pickingCity) {
        CityDialog(
            current = homePlace?.name,
            viewModel = viewModel,
            onDismiss = { pickingCity = false },
        )
    }

    if (showCredits) CreditsDialog(onDismiss = { showCredits = false })
    if (pickingTheme) {
        AlertDialog(
            onDismissRequest = { pickingTheme = false },
            title = { Text(tr("Tema de la app", "App theme")) },
            text = {
                BigChoiceRow(
                    modifier = Modifier.scrollWithBar(),
                    options = ThemeMode.entries.map { it to it.label },
                    selected = themeMode,
                    onSelect = { viewModel.setThemeMode(it); pickingTheme = false },
                )
            },
            confirmButton = {
                TextButton(onClick = { pickingTheme = false }) { Text(tr("Cerrar", "Close"), style = MaterialTheme.typography.titleMedium) }
            },
        )
    }

    if (editing) {
        var text by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr("¿Cómo te llamas?", "What's your name?")) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(30) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setName(text); editing = false }) {
                    Text(tr("Guardar", "Save"), style = MaterialTheme.typography.titleMedium)
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(tr("Cancelar", "Cancel"), style = MaterialTheme.typography.titleMedium) }
            },
        )
    }
}

@Composable
private fun MoreRow(icon: ImageVector, title: String, value: String? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = Blue, background = BlueSoft, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AvatarPickerDialog(
    current: String,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(0) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { AvatarPhoto.save(context, uri) }
                if (saved) onPick(AvatarCatalog.PHOTO_PREFIX + System.currentTimeMillis())
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Elige tu imagen", "Choose your picture")) },
        text = {
            Column(
                Modifier.scrollWithBar(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AvatarCatalog.categories.forEachIndexed { index, (title, _) ->
                        val selected = index == category
                        Surface(
                            onClick = { category = index },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) Orange else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (selected) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            }
                        }
                    }
                }
                AvatarCatalog.categories[category].second.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { emoji ->
                            val value = AvatarCatalog.emoji(emoji)
                            Avatar(
                                avatar = value,
                                size = 64.dp,
                                background = if (value == current) OrangeSoft else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { onPick(value) },
                            )
                        }
                        repeat(4 - row.size) { Box(Modifier.size(64.dp)) }
                    }
                }
                BigButton(
                    text = tr("Elegir foto de la galería", "Choose a photo from the gallery"),
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    icon = Icons.Rounded.PhotoLibrary,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar", "Close"), style = MaterialTheme.typography.titleMedium) } },
        dismissButton = { TextButton(onClick = onClear) { Text(tr("Quitar imagen", "Remove picture"), style = MaterialTheme.typography.titleMedium) } },
    )
}

@Composable
private fun CityDialog(current: String?, viewModel: MoreViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var locating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(text) {
        if (text.trim().length < 2) {
            results = emptyList()
        } else {
            delay(350)
            results = viewModel.searchPlaces(text.trim())
        }
    }

    fun locate() {
        scope.launch {
            locating = true
            message = null
            val place = viewModel.locate()
            locating = false
            if (place != null) {
                viewModel.setHomePlace(place)
                onDismiss()
            } else {
                message = tr("No se pudo obtener tu ubicación. Activa la ubicación del móvil o escribe la ciudad.", "Could not get your location. Turn on your phone's location or type the city.")
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) locate() else message = tr("Sin permiso de ubicación. Escribe la ciudad a mano.", "No location permission. Type the city by hand.")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Mi ciudad", "My city")) },
        text = {
            Column(
                Modifier.scrollWithBar(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    tr("Se usa para el tiempo del inicio, la sugerencia del día, las noticias y la radio de tu zona. Si no eliges ninguna, se detecta sola con el GPS.", "Used for the weather on the home screen, the idea of the day, and local news and radio. If you don't pick one, it is detected automatically with GPS.") +
                        (current?.let { tr(" Ahora: $it.", " Currently: $it.") } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(60) },
                    label = { Text(tr("Ciudad o población", "City or town")) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth(),
                )
                results.forEach { place ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { viewModel.setHomePlace(place); onDismiss() }
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.LocationCity, contentDescription = null, tint = Blue)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(place.name, style = MaterialTheme.typography.titleMedium)
                            if (place.subtitle.isNotBlank()) {
                                Text(place.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                BigButton(
                    text = if (locating) tr("Buscando tu ubicación…", "Finding your location…") else tr("Usar mi ubicación (GPS)", "Use my location (GPS)"),
                    onClick = {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) locate()
                        else permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    },
                    icon = Icons.Rounded.MyLocation,
                    style = ButtonStyle.Soft,
                    enabled = !locating,
                    modifier = Modifier.fillMaxWidth(),
                )
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar", "Close"), style = MaterialTheme.typography.titleMedium) } },
        dismissButton = {
            if (current != null && viewModel.homeIsManual) {
                TextButton(onClick = { viewModel.clearHomePlace(); onDismiss() }) {
                    Text(tr("Detectar sola", "Detect automatically"), style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    )
}
