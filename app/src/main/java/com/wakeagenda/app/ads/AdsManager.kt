package com.wakeagenda.app.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.wakeagenda.app.analytics.Analytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Punto único de decisión sobre anuncios: solo se piden si el usuario NO es Premium,
 * ya dio (o no hace falta) el consentimiento y el SDK de Google está inicializado.
 *
 * Reglas de diseño: nunca hay anuncios en la pantalla de alarma sonando ni en los avisos de eventos
 * (son otras Activity que no usan este gestor).
 */
@Singleton
class AdsManager @Inject constructor(
    @ApplicationContext private val context: Context,
    val consent: ConsentManager,
    val premium: PremiumManager,
    private val analytics: Analytics,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("wakeagenda_ads", Context.MODE_PRIVATE)
    private val initStarted = AtomicBoolean(false)
    private val sdkReady = MutableStateFlow(false)

    /** true cuando se pueden mostrar anuncios ahora mismo. */
    val adsEnabled: StateFlow<Boolean> = combine(
        consent.canRequestAds, premium.isPremium, sdkReady,
    ) { canRequest, isPremium, ready -> canRequest && !isPremium && ready }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private var interstitial: InterstitialAd? = null
    private var loadedAt = 0L
    private var nextInterstitialAttempt = 0L
    private fun freshInterstitial(): InterstitialAd? {
        if (!MediationPolicy.fresh(android.os.SystemClock.elapsedRealtime() - loadedAt)) interstitial = null
        return interstitial
    }
    private var loadingInterstitial = false
    private val retryHandler = Handler(Looper.getMainLooper())
    private var interstitialFailures = 0
    private var appOpenFailures = 0

    /** Espera antes de reintentar tras [failures] fallos seguidos: 30 s, 1 min, 2 min… hasta 10 min. */
    private fun backoff(failures: Int): Long = (30_000L shl (failures - 1).coerceIn(0, 5)).coerceAtMost(10 * 60_000L)
    private var lastFullScreenAt = 0L

    init {
        // Inicia el SDK en cuanto se puede (consentimiento listo y no Premium); también si deja de ser Premium.
        scope.launch {
            combine(consent.canRequestAds, premium.isPremium) { canRequest, isPremium -> canRequest && !isPremium }
                .collect { if (it) initializeSdk() }
        }
        scope.launch { adsEnabled.collect { if (it) { preloadInterstitial(); preloadAppOpen() } else {
            interstitial = null
            appOpenAd = null
            retryHandler.removeCallbacksAndMessages(null)
            nextInterstitialAttempt = 0L
        } } }
    }

    // ---------- Anuncio de apertura: uno de cada [OPENS_PER_APP_OPEN] veces que se abre la app ----------
    //
    // Cuenta como «abrir» arrancar la app y volver a ella tras [BACKGROUND_MIN_MS] fuera (así no cuentan un
    // selector de fotos o un permiso). Solo se muestra sobre la pantalla principal: nunca sobre la alarma sonando,
    // el aviso de un evento ni otra pantalla propia. Un anuncio de apertura caduca a las 4 horas.

    private var appOpenAd: AppOpenAd? = null
    private var appOpenLoadedAt = 0L
    private var loadingAppOpen = false
    private var showingFullScreen = false
    /** Toca anuncio de apertura en esta apertura; se muestra si llega a cargarse en [APP_OPEN_WAIT_MS]. */
    private var appOpenDueSince = 0L
    private var startedActivities = 0
    private var backgroundSince = 0L
    private var resumedActivity: Activity? = null

    private val foregroundWatcher = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (startedActivities++ == 0) {
                val away = backgroundSince == 0L || System.currentTimeMillis() - backgroundSince >= BACKGROUND_MIN_MS
                if (away) onAppOpened()
            }
        }

        override fun onActivityStopped(activity: Activity) {
            startedActivities = (startedActivities - 1).coerceAtLeast(0)
            if (startedActivities == 0) backgroundSince = System.currentTimeMillis()
        }

        override fun onActivityResumed(activity: Activity) {
            resumedActivity = activity
            preloadInterstitial()
            tryShowAppOpen()
        }

        override fun onActivityPaused(activity: Activity) {
            if (resumedActivity === activity) resumedActivity = null
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    init {
        // Después de declarar [foregroundWatcher] (las propiedades se inicializan en orden).
        (context as? Application)?.registerActivityLifecycleCallbacks(foregroundWatcher)
    }

    private fun onAppOpened() {
        val opens = prefs.getInt(KEY_OPENS, 0) + 1
        if (opens < OPENS_PER_APP_OPEN) {
            prefs.edit().putInt(KEY_OPENS, opens).apply()
            preloadAppOpen()
            return
        }
        // El contador no se reinicia hasta que el anuncio se muestra de verdad.
        prefs.edit().putInt(KEY_OPENS, opens).apply()
        appOpenDueSince = System.currentTimeMillis()
        preloadAppOpen()
    }

    private fun appOpenFresh(): Boolean =
        appOpenAd != null && System.currentTimeMillis() - appOpenLoadedAt < APP_OPEN_EXPIRY_MS

    private fun preloadAppOpen() {
        if (loadingAppOpen || appOpenFresh() || !adsEnabled.value) return
        appOpenAd = null
        loadingAppOpen = true
        AppOpenAd.load(
            context,
            AdIds.appOpen,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    loadingAppOpen = false
                    if (!adsEnabled.value) return
                    appOpenFailures = 0
                    ad.setOnPaidEventListener { analytics.adImpression("app_open", it) }
                    appOpenAd = ad
                    appOpenLoadedAt = System.currentTimeMillis()
                    tryShowAppOpen()
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingAppOpen = false
                    appOpenAd = null
                    if (!adsEnabled.value) return
                    // Sin anuncio (sin conexión, sin demanda…): se vuelve a intentar más tarde para la próxima apertura.
                    appOpenFailures++
                    retryHandler.postDelayed({ preloadAppOpen() }, backoff(appOpenFailures))
                }
            },
        )
    }

    private fun tryShowAppOpen() {
        if (appOpenDueSince == 0L) return
        val now = System.currentTimeMillis()
        // Si tarda demasiado en cargar, no aparece de repente cuando el usuario ya está usando la app: queda para la próxima.
        if (now - appOpenDueSince > APP_OPEN_WAIT_MS) {
            appOpenDueSince = 0L
            return
        }
        val activity = resumedActivity ?: return
        if (activity !is com.wakeagenda.app.MainActivity || activity.isFinishing || activity.isDestroyed) return
        if (!adsEnabled.value || showingFullScreen || !appOpenFresh()) return
        // Con una alarma sonando (o su pantalla abierta) la app va a la alarma: nada de anuncios.
        if (com.wakeagenda.app.alarm.RingingState.alarmId.value != null ||
            com.wakeagenda.app.alarm.RingingState.screenAlarmId.value != null
        ) return
        if (now - lastFullScreenAt < APP_OPEN_MIN_GAP_MS) {
            appOpenDueSince = 0L
            return
        }
        val ad = appOpenAd ?: return
        appOpenAd = null
        appOpenDueSince = 0L
        showingFullScreen = true
        lastFullScreenAt = now
        prefs.edit().putInt(KEY_OPENS, 0).apply()
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                showingFullScreen = false
                preloadAppOpen()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                showingFullScreen = false
                preloadAppOpen()
            }
        }
        ad.show(activity)
    }

    /** Llamar al abrir la app (MainActivity.onCreate). */
    fun start(activity: Activity) {
        premium.connect()
        consent.gather(activity)
    }

    private fun initializeSdk() {
        if (!initStarted.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            MobileAds.setRequestConfiguration(
                RequestConfiguration.Builder()
                    // Anuncios aptos para todos los públicos (una app de despertador y agenda).
                    .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
                    .build(),
            )
            MobileAds.initialize(context) { status ->
                if (com.wakeagenda.app.BuildConfig.DEBUG) {
                    status.adapterStatusMap.forEach { (name, adapter) ->
                        android.util.Log.d("WakeAds", "$name: ${adapter.initializationState}")
                    }
                }
                sdkReady.value = true
            }
        }
    }

    // ---------- Intersticial: solo en pausas naturales (tras guardar una alarma o un evento, entre preguntas del Trivial) ----------

    private fun preloadInterstitial() {
        if (loadingInterstitial || freshInterstitial() != null || !adsEnabled.value) return
        val host = resumedActivity as? com.wakeagenda.app.MainActivity ?: return
        if (host.isFinishing || host.isDestroyed || android.os.SystemClock.elapsedRealtime() < nextInterstitialAttempt) return
        loadingInterstitial = true
        InterstitialAd.load(
            host,
            AdIds.interstitial,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loadingInterstitial = false
                    if (!adsEnabled.value) return
                    interstitialFailures = 0
                    ad.setOnPaidEventListener { analytics.adImpression("interstitial", it) }
                    loadedAt = android.os.SystemClock.elapsedRealtime()
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingInterstitial = false
                    interstitial = null
                    // Se reintenta solo, para tenerlo listo en el próximo guardado o pausa del Trivial.
                    interstitialFailures++
                    if (!adsEnabled.value) return
                    val wait = backoff(interstitialFailures)
                    nextInterstitialAttempt = android.os.SystemClock.elapsedRealtime() + wait
                    retryHandler.postDelayed({ preloadInterstitial() }, wait)
                }
            },
        )
    }

    /**
     * Se llama cada vez que el usuario guarda una alarma o un evento: muestra un intersticial en cada guardado, con al
     * menos [MIN_INTERVAL_MS] desde el anterior (de cualquier tipo) para no encadenar anuncios.
     */
    fun onItemSaved(activity: Activity) {
        if (!adsEnabled.value) return
        val now = System.currentTimeMillis()
        val ad = freshInterstitial()
        if (ad == null || now - lastFullScreenAt < MIN_INTERVAL_MS) {
            preloadInterstitial()
            return
        }
        lastFullScreenAt = now
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = preloadInterstitial()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = preloadInterstitial()
        }
        // Un instante después de cerrar la pantalla de edición, para que la transición termine.
        Handler(Looper.getMainLooper()).postDelayed({
            if (adsEnabled.value && resumedActivity === activity && !showingFullScreen &&
                !activity.isFinishing && !activity.isDestroyed
            ) ad.show(activity) else preloadInterstitial()
        }, 350)
    }

    // ---------- Trivial: un intersticial cada 5 preguntas, al pasar a la siguiente (pausa entre preguntas) ----------

    /** Se llama al responder una pregunta del Trivial (el recuento sigue entre rondas: salir y volver no lo reinicia). */
    fun onTriviaAnswered() {
        if (!adsEnabled.value) return
        val answered = prefs.getInt(KEY_TRIVIA, 0) + 1
        prefs.edit().putInt(KEY_TRIVIA, answered).apply()
        // Se tiene listo antes de la pausa para que no aparezca con retraso.
        if (answered >= TRIVIA_QUESTIONS_PER_AD - 1) preloadInterstitial()
    }

    /**
     * El usuario pulsa «Siguiente» / «Ver resultado». Si ya lleva [TRIVIA_QUESTIONS_PER_AD] preguntas, se muestra el
     * intersticial y [onContinue] (pasar de pregunta) se ejecuta al cerrarlo; si no toca o no hay anuncio cargado,
     * enseguida. Si no estaba listo, se vuelve a intentar en la siguiente pregunta.
     */
    fun onTriviaNext(activity: Activity, onContinue: () -> Unit) {
        val ad = freshInterstitial()
        val now = System.currentTimeMillis()
        val due = adsEnabled.value && prefs.getInt(KEY_TRIVIA, 0) >= TRIVIA_QUESTIONS_PER_AD
        if (showingFullScreen || resumedActivity !== activity || activity.isDestroyed || !due || ad == null || now - lastFullScreenAt < TRIVIA_MIN_GAP_MS || activity.isFinishing) {
            if (due) preloadInterstitial()
            onContinue()
            return
        }
        prefs.edit().putInt(KEY_TRIVIA, 0).apply()
        lastFullScreenAt = now
        interstitial = null
        var continued = false
        fun proceed() {
            if (continued) return
            continued = true
            preloadInterstitial()
            onContinue()
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = proceed()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = proceed()
        }
        ad.show(activity)
    }

    private companion object {
        const val OPENS_PER_APP_OPEN = 3
        const val KEY_OPENS = "opens_since_app_open"
        /** Fuera de la app al menos este tiempo para que volver cuente como abrirla. */
        const val BACKGROUND_MIN_MS = 30 * 1000L
        /** Si el anuncio de apertura no está listo en este tiempo, se deja para la siguiente apertura. */
        const val APP_OPEN_WAIT_MS = 4 * 1000L
        const val APP_OPEN_EXPIRY_MS = 4 * 60 * 60 * 1000L
        /** Nunca justo después de otro anuncio a pantalla completa. */
        const val APP_OPEN_MIN_GAP_MS = 60 * 1000L
        /** Mínimo entre dos anuncios a pantalla completa al guardar (2 min). */
        const val MIN_INTERVAL_MS = 2 * 60 * 1000L
        const val TRIVIA_QUESTIONS_PER_AD = 5
        /** Nunca dos intersticiales seguidos: al menos 45 s entre uno y otro aunque se responda muy deprisa. */
        const val TRIVIA_MIN_GAP_MS = 45 * 1000L
        const val KEY_TRIVIA = "trivia_answers_since_interstitial"
    }
}
