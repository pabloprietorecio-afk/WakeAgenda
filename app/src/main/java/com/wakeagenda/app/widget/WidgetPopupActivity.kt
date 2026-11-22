package com.wakeagenda.app.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.morning.RadioStations
import com.wakeagenda.app.ui.home.HomeViewModel
import com.wakeagenda.app.ui.home.NewsDialog
import com.wakeagenda.app.ui.home.RadioDialog
import com.wakeagenda.app.ui.home.WeatherForecastDialog
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.ui.tv.TvDialog
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Ventana emergente de los botones del widget «Mi día» (Noticias, Radio, TV y Tiempo): enseña la misma ventana de la
 * app sobre la pantalla de inicio, con el fondo translúcido y sin abrir WakeAgenda. Al cerrarla se vuelve donde se
 * estaba. Solo «Hazte Premium» abre la app.
 */
@AndroidEntryPoint
class WidgetPopupActivity : ComponentActivity() {

    private val home: HomeViewModel by viewModels()
    private val premium: AdsViewModel by viewModels()
    @Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs

    private var kind by mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        start(intent)
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                when (kind) {
                    WidgetLinks.NEWS -> NewsPopup()
                    WidgetLinks.RADIO -> RadioPopup()
                    WidgetLinks.TV -> TvPopup()
                    WidgetLinks.WEATHER -> WeatherPopup()
                    WidgetLinks.PODCAST -> com.wakeagenda.app.ui.podcast.PodcastDialog(
                        onDismiss = { finish() },
                        initialQuery = intent?.getStringExtra(WidgetLinks.EXTRA_PODCAST_QUERY),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        start(intent)
    }

    /** Qué ventana se pidió; si no es ninguna conocida, se cierra. */
    private fun start(intent: Intent?) {
        val target = intent?.getStringExtra(WidgetLinks.EXTRA_TARGET)
        when (target) {
            WidgetLinks.NEWS -> home.loadNews()
            WidgetLinks.TV -> home.loadTvChannels()
            WidgetLinks.WEATHER -> home.loadForecast()
            WidgetLinks.RADIO, WidgetLinks.PODCAST -> Unit
            else -> { finish(); return }
        }
        kind = target
    }

    override fun onStop() {
        super.onStop()
        WakeWidgets.refreshAll(this)
    }

    private fun goPremium() {
        startActivity(WidgetLinks.open(this, WidgetLinks.PREMIUM))
        finish()
    }

    @androidx.compose.runtime.Composable
    private fun NewsPopup() {
        val news by home.news.collectAsStateWithLifecycle()
        val reading by home.reading.collectAsStateWithLifecycle()
        NewsDialog(
            result = news,
            readingIndex = reading,
            radioStations = RadioStations.forCountry(home.homeCountry()),
            radioState = home.radioState.collectAsStateWithLifecycle().value,
            onPlayRadio = home::playRadio,
            onStopRadio = home::stopRadio,
            tvChannels = home.tvChannels.collectAsStateWithLifecycle().value,
            onLoadTv = home::loadTvChannels,
            favoriteTv = home.favoriteTv.collectAsStateWithLifecycle().value,
            onToggleFavoriteTv = home::toggleFavoriteTv,
            favoriteRadio = home.favoriteRadio.collectAsStateWithLifecycle().value,
            onToggleFavoriteRadio = home::toggleFavoriteRadio,
            onWatchTv = {
                home.stopRadio()
                home.stopReading()
            },
            isPremium = premium.isPremium.collectAsStateWithLifecycle().value,
            onGoPremium = ::goPremium,
            onToggleRead = home::toggleReadNews,
            onDismiss = {
                home.stopReading()
                finish()
            },
        )
    }

    @androidx.compose.runtime.Composable
    private fun RadioPopup() {
        RadioDialog(
            stations = RadioStations.forCountry(home.homeCountry()),
            state = home.radioState.collectAsStateWithLifecycle().value,
            favorites = home.favoriteRadio.collectAsStateWithLifecycle().value,
            onToggleFavorite = home::toggleFavoriteRadio,
            onPlay = home::playRadio,
            onStop = home::stopRadio,
            onDismiss = { finish() },
            isPremium = premium.isPremium.collectAsStateWithLifecycle().value,
            onGoPremium = ::goPremium,
        )
    }

    @androidx.compose.runtime.Composable
    private fun TvPopup() {
        TvDialog(
            result = home.tvChannels.collectAsStateWithLifecycle().value,
            isPremium = premium.isPremium.collectAsStateWithLifecycle().value,
            favorites = home.favoriteTv.collectAsStateWithLifecycle().value,
            onToggleFavorite = home::toggleFavoriteTv,
            onGoPremium = ::goPremium,
            onWatching = {
                home.stopRadio()
                home.stopReading()
            },
            onDismiss = { finish() },
            initialChannel = intent?.getStringExtra(WidgetLinks.EXTRA_TV_CHANNEL),
        )
    }

    @androidx.compose.runtime.Composable
    private fun WeatherPopup() {
        val forecast by home.forecast.collectAsStateWithLifecycle()
        WeatherForecastDialog(
            state = forecast,
            onDismiss = {
                home.resetForecastPlace()
                finish()
            },
            onSearch = home::searchPlaces,
            onChoosePlace = home::chooseForecastPlace,
        )
    }
}
