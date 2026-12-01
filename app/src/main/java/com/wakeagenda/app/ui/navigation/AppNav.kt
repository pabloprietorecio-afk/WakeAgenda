package com.wakeagenda.app.ui.navigation

import com.wakeagenda.app.i18n.tr
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Attractions
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.wakeagenda.app.ui.stats.StatsScreen
import com.wakeagenda.app.ui.trivia.TriviaScreen
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ads.BannerAd
import com.wakeagenda.app.ui.premium.PremiumScreen
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.ui.agenda.AgendaScreen
import com.wakeagenda.app.ui.agenda.EventEditScreen
import com.wakeagenda.app.ui.alarms.AlarmEditScreen
import com.wakeagenda.app.ui.alarms.AlarmListScreen
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.home.HomeScreen
import com.wakeagenda.app.ui.ideas.IdeasScreen
import com.wakeagenda.app.ui.more.MoreScreen
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.Violet

object Routes {
    const val HOME = "home"
    const val ALARMS = "alarms"
    const val AGENDA = "agenda"
    const val IDEAS = "ideas"
    const val MORE = "more"
    const val STATS = "stats"
    const val TRIVIA = "trivia"
    const val PREMIUM = "premium"
    const val NOTES = "notes"
    const val ALARM_EDIT = "alarm_edit/{id}"
    const val EVENT_EDIT = "event_edit/{id}?date={date}&occ={occ}"
    fun alarmEdit(id: Long) = "alarm_edit/$id"
    /** [dateEpochDay]: día con el que arranca un evento nuevo (el elegido en la agenda); -1 = hoy. */
    fun eventEdit(id: Long, dateEpochDay: Long = -1L, occurrenceEpochDay: Long = -1L) =
        "event_edit/$id?date=$dateEpochDay&occ=$occurrenceEpochDay"

    /** Editar un evento; en una serie se indica de qué fecha se abrió (para borrar solo esa ocurrencia). */
    fun eventEdit(event: com.wakeagenda.app.domain.model.Event): String = eventEdit(
        event.id,
        occurrenceEpochDay = java.time.Instant.ofEpochMilli(event.startMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay(),
    )
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val accent: @Composable () -> Color)

private fun tabIndexOf(route: String?): Int = tabs.indexOfFirst { it.route == route }

private val tabs: List<Tab> get() = listOf(
    Tab(Routes.HOME, tr("Inicio", "Home", "Accueil", "Start", "Home", "ホーム"), Icons.Rounded.Home) { Orange },
    Tab(Routes.ALARMS, tr("Alarmas", "Alarms", "Alarmes", "Wecker", "Sveglie", "アラーム"), Icons.Rounded.Alarm) { Orange },
    Tab(Routes.AGENDA, tr("Agenda", "Agenda", "Agenda", "Agenda", "Agenda", "アジェンダ"), Icons.Rounded.CalendarMonth) { Blue },
    Tab(Routes.IDEAS, tr("Ocio", "Leisure", "Loisirs", "Freizeit", "Svago", "レジャー"), Icons.Rounded.Attractions) { Amber },
    Tab(Routes.TRIVIA, tr("Trivial", "Trivia", "Quiz", "Quiz", "Quiz", "トリビア"), Icons.Rounded.SportsEsports) { Violet },
    Tab(Routes.MORE, tr("Ajustes", "Settings", "Réglages", "Optionen", "Opzioni", "設定"), Icons.Rounded.Settings) { Orange },
)

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    val idArg = listOf(navArgument("id") { type = NavType.LongType })
    val eventArgs = idArg + navArgument("date") { type = NavType.LongType; defaultValue = -1L } +
        navArgument("occ") { type = NavType.LongType; defaultValue = -1L }

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val swipeThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 90.dp.toPx() }

    // Banner de anuncio: solo en Alarmas y Agenda, nunca para Premium ni sin consentimiento.
    val adsViewModel: AdsViewModel = hiltViewModel()
    val adsEnabled by adsViewModel.adsEnabled.collectAsStateWithLifecycle()
    val onBannerRoute = route == Routes.ALARMS || route == Routes.AGENDA
    // Se crea la primera vez que se visita una de esas pantallas y se mantiene (sin recargar al cambiar de pestaña).
    var bannerCreated by rememberSaveable { mutableStateOf(false) }
    if (adsEnabled && onBannerRoute) bannerCreated = true
    var bannerLoaded by remember { mutableStateOf(false) }
    // Si pasa a Premium (o se retira el consentimiento) se descarta el banner y se reinicia su estado.
    LaunchedEffect(adsEnabled) {
        if (!adsEnabled) {
            bannerCreated = false
            bannerLoaded = false
        }
    }
    val bannerVisible = adsEnabled && bannerCreated && bannerLoaded && onBannerRoute && showBar
    val bannerSlot = if (bannerVisible) com.wakeagenda.app.ads.bannerSlotDp(androidx.compose.ui.platform.LocalContext.current).dp else 0.dp

    fun goTab(target: String) {
        nav.navigate(target) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Toques de los widgets de la pantalla de inicio: alarma o evento nuevo, una alarma concreta, una pestaña…
    // Se espera a que la navegación tenga su pantalla inicial (al abrir la app en frío aún no la tiene).
    val widgetTarget by com.wakeagenda.app.widget.PendingWidgetNav.target.collectAsStateWithLifecycle()
    val navReady = entry != null
    LaunchedEffect(widgetTarget, navReady) {
        val target = widgetTarget ?: return@LaunchedEffect
        if (!navReady) return@LaunchedEffect
        com.wakeagenda.app.widget.PendingWidgetNav.clear()
        runCatching {
            when (target) {
                com.wakeagenda.app.widget.WidgetLinks.NEW_ALARM -> nav.navigate(Routes.alarmEdit(-1L))
                com.wakeagenda.app.widget.WidgetLinks.NEW_EVENT -> nav.navigate(Routes.eventEdit(-1L))
                com.wakeagenda.app.widget.WidgetLinks.DICTATE_EVENT -> {
                    com.wakeagenda.app.widget.PendingDictation.request()
                    nav.navigate(Routes.eventEdit(-1L))
                }
                com.wakeagenda.app.widget.WidgetLinks.ALARMS -> goTab(Routes.ALARMS)
                com.wakeagenda.app.widget.WidgetLinks.AGENDA -> goTab(Routes.AGENDA)
                com.wakeagenda.app.widget.WidgetLinks.TRIVIA -> goTab(Routes.TRIVIA)
                com.wakeagenda.app.widget.WidgetLinks.PREMIUM -> nav.navigate(Routes.PREMIUM)
                com.wakeagenda.app.widget.WidgetLinks.NOTES -> nav.navigate(Routes.NOTES) { launchSingleTop = true }
                else -> com.wakeagenda.app.widget.WidgetLinks.alarmIdOf(target)?.let { nav.navigate(Routes.alarmEdit(it)) }
            }
        }
    }

    val sceneryViewModel: com.wakeagenda.app.ui.components.SceneryViewModel = hiltViewModel()
    val scene by sceneryViewModel.scene.collectAsStateWithLifecycle()
    val skyNow by sceneryViewModel.sky.collectAsStateWithLifecycle()

    androidx.compose.runtime.CompositionLocalProvider(
        com.wakeagenda.app.ui.components.LocalScenery provides scene,
        com.wakeagenda.app.ui.components.LocalSkyNow provides skyNow,
    ) {
    AppBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            // Paisaje discreto detrás de la cabecera de cada pestaña (Inicio ya tiene el suyo, grande).
            com.wakeagenda.app.ui.components.SceneryBand(visible = showBar && route != Routes.HOME)
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (showBar) Modifier.padding(bottom = 96.dp + navInset + bannerSlot)
                        else Modifier.navigationBarsPadding().imePadding(),
                    )
                    // Deslizar con el dedo cambia de pestaña. Si una pantalla tiene su propio desplazamiento
                    // horizontal (listas de horas, calendario…) ese gesto tiene preferencia.
                    .pointerInput(route, showBar) {
                        // En el Trivial no se cambia de pestaña deslizando: se podría salir de una partida sin querer.
                        if (!showBar || route == Routes.TRIVIA) return@pointerInput
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragCancel = { total = 0f },
                            onDragEnd = {
                                val index = tabIndexOf(route)
                                val threshold = swipeThreshold
                                when {
                                    total <= -threshold && index in 0 until tabs.lastIndex -> goTab(tabs[index + 1].route)
                                    total >= threshold && index > 0 -> goTab(tabs[index - 1].route)
                                }
                                total = 0f
                            },
                            onHorizontalDrag = { _, dragAmount -> total += dragAmount },
                        )
                    },
                enterTransition = {
                    val from = tabIndexOf(initialState.destination.route)
                    val to = tabIndexOf(targetState.destination.route)
                    if (from >= 0 && to >= 0) {
                        slideInHorizontally { w -> if (to > from) w / 3 else -w / 3 } + fadeIn()
                    } else {
                        slideInHorizontally { it / 10 } + fadeIn()
                    }
                },
                exitTransition = {
                    val from = tabIndexOf(initialState.destination.route)
                    val to = tabIndexOf(targetState.destination.route)
                    if (from >= 0 && to >= 0) {
                        slideOutHorizontally { w -> if (to > from) -w / 3 else w / 3 } + fadeOut()
                    } else {
                        fadeOut()
                    }
                },
                popEnterTransition = { fadeIn() },
                popExitTransition = { slideOutHorizontally { it / 10 } + fadeOut() },
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onNewAlarm = { nav.navigate(Routes.alarmEdit(-1L)) },
                        onNewEvent = { nav.navigate(Routes.eventEdit(-1L)) },
                        onEditAlarm = { nav.navigate(Routes.alarmEdit(it)) },
                        onEditEvent = { nav.navigate(Routes.eventEdit(it)) },
                        onOpenAgenda = { goTab(Routes.AGENDA) },
                        onOpenPremium = { nav.navigate(Routes.PREMIUM) },
                        onOpenMore = { goTab(Routes.MORE) },
                        onOpenNotes = { nav.navigate(Routes.NOTES) { launchSingleTop = true } },
                    )
                }
                composable(Routes.ALARMS) {
                    AlarmListScreen(onEdit = { nav.navigate(Routes.alarmEdit(it)) })
                }
                composable(Routes.AGENDA) {
                    AgendaScreen(
                        onEdit = { nav.navigate(Routes.eventEdit(it)) },
                        onNew = { day -> nav.navigate(Routes.eventEdit(-1L, day.toEpochDay())) },
                        onOpenPremium = { nav.navigate(Routes.PREMIUM) },
                        onOpenNotes = { nav.navigate(Routes.NOTES) { launchSingleTop = true } },
                    )
                }
                composable(Routes.NOTES) { com.wakeagenda.app.ui.notes.NotesScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.IDEAS) { IdeasScreen(onOpenPremium = { nav.navigate(Routes.PREMIUM) }) }
                composable(Routes.MORE) {
                    MoreScreen(
                        onOpenStats = { nav.navigate(Routes.STATS) },
                        onOpenPremium = { nav.navigate(Routes.PREMIUM) },
                    )
                }
                composable(Routes.PREMIUM) { PremiumScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.STATS) {
                    StatsScreen(onBack = { nav.popBackStack() }, onPlay = { goTab(Routes.TRIVIA) })
                }
                composable(Routes.TRIVIA) { TriviaScreen(onBack = { goTab(Routes.HOME) }) }
                composable(Routes.ALARM_EDIT, arguments = idArg) {
                    AlarmEditScreen(onClose = { nav.popBackStack() })
                }
                composable(Routes.EVENT_EDIT, arguments = eventArgs) {
                    EventEditScreen(onClose = { nav.popBackStack() })
                }
            }

            com.wakeagenda.app.ui.agenda.EventDetailHost(onEdit = { nav.navigate(Routes.eventEdit(it)) })

            if (adsEnabled && bannerCreated) {
                BannerAd(
                    visible = onBannerRoute,
                    onLoadedChange = { bannerLoaded = it },
                    onRemoveAds = { nav.navigate(Routes.PREMIUM) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 96.dp + navInset + 8.dp),
                )
            }

            if (showBar) {
                FloatingBar(
                    current = route,
                    onSelect = ::goTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            // Botón lila del asistente IA, como en A Chess Way: en todas las pantallas, encima de la barra.
            com.wakeagenda.app.ui.components.AiFab(
                bottomOffset = if (showBar) 96.dp + navInset + bannerSlot + 18.dp else navInset + 96.dp,
            )
        }
    }
    }
}

@Composable
private fun FloatingBar(current: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .shadow(14.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        // Con letra grande (≥ 130 %) seis etiquetas no caben: solo se rotula la pestaña activa, que gana ancho.
        val largeText = com.wakeagenda.app.ui.components.isLargeText()
        tabs.forEach { tab ->
            val selected = tab.route == current
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(if (largeText && selected) 1.8f else 1f)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClickLabel = tab.label) { onSelect(tab.route) }
                    .padding(vertical = 6.dp),
            ) {
                Icon(
                    tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) tab.accent() else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
                if (!largeText || selected) {
                    // Se encoge un poco antes que cortarse en «Alar…».
                    com.wakeagenda.app.ui.components.AutoShrinkText(
                        tab.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) tab.accent() else MaterialTheme.colorScheme.onSurfaceVariant,
                        minFontSize = 9.sp,
                    )
                }
            }
        }
    }
}
