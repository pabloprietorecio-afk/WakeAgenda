package com.wakeagenda.app.ui.alarmring

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.WeatherScene
import com.wakeagenda.app.ui.components.sceneColors
import com.wakeagenda.app.ui.components.skyKindFor
import com.wakeagenda.app.ui.components.weatherVisual
import com.wakeagenda.app.ui.home.weatherIconFor
import com.wakeagenda.app.ui.home.weatherIconTint
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.util.rememberClockText
import com.wakeagenda.app.weather.PlaceService
import com.wakeagenda.app.weather.WeatherService
import com.wakeagenda.app.weather.WeekForecast
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Carga el tiempo actual y la previsión para el fondo de la pantalla del temporizador.
 * La ubicación es la del móvil si hay permiso, si no la ciudad elegida en «Más → Mi ciudad».
 */
@HiltViewModel
class TimerRingWeatherViewModel @Inject constructor(
    private val weatherService: WeatherService,
    private val placeService: PlaceService,
    private val userPrefs: UserPrefs,
) : ViewModel() {
    private val _data = MutableStateFlow<WeekForecast?>(null)
    val data: StateFlow<WeekForecast?> = _data.asStateFlow()

    init {
        viewModelScope.launch {
            _data.value = load()
        }
    }

    private suspend fun load(): WeekForecast? {
        val coords = coords() ?: return null
        return weatherService.weekForecast(coords.first, coords.second)
    }

    private suspend fun coords(): Pair<Double, Double>? {
        if (placeService.hasLocationPermission()) {
            placeService.currentLocation()?.let { return it.latitude to it.longitude }
        }
        userPrefs.homePlace.value?.let { return it.latitude to it.longitude }
        return null
    }
}

/**
 * Pantalla del temporizador que ha terminado: fondo animado según el tiempo real (sol, nubes,
 * lluvia, nieve…), con el clima actual y la previsión de los días venideros, la hora, «Tu
 * temporizador ha terminado» y un único botón STOP. La previsión y el clima solo se ven en
 * esta pantalla (la de la alarma de preguntas se mantiene limpia).
 */
@Composable
fun TimerRingScreen(onStop: () -> Unit, label: String = "") {
    val time by rememberClockText()
    val viewModel: TimerRingWeatherViewModel = hiltViewModel()
    val data by viewModel.data.collectAsStateWithLifecycle()

    val current = data?.current
    val kind = skyKindFor(current?.code)
    val night = current?.let { !it.isDay } ?: (LocalTime.now().hour >= 21 || LocalTime.now().hour < 7)
    val scene = sceneColors(kind, night)
    val ink = if (scene.dark) Color.White else Color(0xFF1B2440)

    val pulse = rememberInfiniteTransition(label = "timerRingPulse")
    val beat by pulse.animateFloat(
        initialValue = 1f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "timerRingBeat",
    )

    Box(Modifier.fillMaxSize()) {
        WeatherScene(kind, night, LocalDate.now().monthValue in 9..11, Modifier.matchParentSize())
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                time,
                style = MaterialTheme.typography.displayLarge,
                fontSize = 64.sp,
                lineHeight = 68.sp,
                color = ink,
            )

            // Clima actual y previsión: solo en esta pantalla.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                data?.let { d ->
                    val c = d.current
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${c.tempC}°",
                                style = MaterialTheme.typography.displayLarge,
                                fontSize = 48.sp,
                                lineHeight = 52.sp,
                                fontWeight = FontWeight.Bold,
                                color = ink,
                            )
                            Text(
                                weatherVisual(c.code).label,
                                style = MaterialTheme.typography.titleMedium,
                                color = ink,
                            )
                        }
                        Icon(
                            weatherIconFor(c.code, c.isDay),
                            contentDescription = weatherVisual(c.code).label,
                            tint = if (scene.dark) Color.White else weatherIconTint(c.code, c.isDay),
                            modifier = Modifier.size(56.dp),
                        )
                    }
                    val days = d.days
                    if (days.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            days.drop(1).take(3).forEach { day ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        forecastDayName(day),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ink.copy(alpha = 0.8f),
                                        maxLines = 1,
                                    )
                                    Icon(
                                        weatherIconFor(day.code, true),
                                        contentDescription = null,
                                        tint = if (scene.dark) Color.White else weatherIconTint(day.code, true),
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Text(
                                        "${day.maxC}°",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ink,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.Timer, null, tint = Orange,
                    modifier = Modifier.height(96.dp).graphicsLayer { scaleX = beat; scaleY = beat },
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    tr(
                        "Tu temporizador ha terminado",
                        "Your timer has finished",
                        "Ton minuteur est terminé",
                        "Dein Timer ist abgelaufen",
                        "Il tuo timer è terminato",
                        "タイマーが終了しました",
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    color = ink,
                )
                // Aviso creado por voz: lo que el usuario dictó («Sacar la ropa»), bien grande.
                if (label.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        color = Orange,
                    )
                }
            }
            BigButton(
                text = tr("STOP", "STOP", "STOP", "STOPP", "STOP", "ストップ"),
                onClick = onStop,
                icon = Icons.Rounded.Stop,
                style = ButtonStyle.Danger,
                modifier = Modifier.fillMaxWidth().height(96.dp),
            )
        }
    }
}

/** Nombre corto para la previsión: «Mañana» si es el siguiente día, si no el día de la semana en el idioma de la app. */
private fun forecastDayName(day: com.wakeagenda.app.weather.DayForecast): String {
    if (day.date == LocalDate.now().plusDays(1)) {
        return tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani", "明日")
    }
    return day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale())
        .replaceFirstChar { if (it.isLowerCase()) it.uppercaseChar() else it }
}
