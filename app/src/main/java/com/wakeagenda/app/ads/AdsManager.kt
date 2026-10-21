package com.wakeagenda.app.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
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
    private var loadingInterstitial = false
    private var lastInterstitialAt = 0L

    init {
        // Inicia el SDK en cuanto se puede (consentimiento listo y no Premium); también si deja de ser Premium.
        scope.launch {
            combine(consent.canRequestAds, premium.isPremium) { canRequest, isPremium -> canRequest && !isPremium }
                .collect { if (it) initializeSdk() }
        }
        scope.launch { adsEnabled.collect { if (it) preloadInterstitial() } }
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
            MobileAds.initialize(context) { sdkReady.value = true }
        }
    }

    // ---------- Intersticial: pocos y solo en pausas naturales (tras guardar una alarma o un evento) ----------

    private fun preloadInterstitial() {
        if (loadingInterstitial || interstitial != null || !adsEnabled.value) return
        loadingInterstitial = true
        InterstitialAd.load(
            context,
            AdIds.interstitial,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loadingInterstitial = false
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingInterstitial = false
                    interstitial = null
                }
            },
        )
    }

    /**
     * Se llama cada vez que el usuario guarda una alarma o un evento. Muestra un intersticial como
     * máximo cada [SAVES_PER_INTERSTITIAL] guardados y con al menos [MIN_INTERVAL_MS] entre uno y otro.
     */
    fun onItemSaved(activity: Activity) {
        if (!adsEnabled.value) return
        val saves = prefs.getInt(KEY_SAVES, 0) + 1
        if (saves < SAVES_PER_INTERSTITIAL) {
            prefs.edit().putInt(KEY_SAVES, saves).apply()
            return
        }
        val now = System.currentTimeMillis()
        val ad = interstitial
        if (ad == null || now - lastInterstitialAt < MIN_INTERVAL_MS) {
            // Se conserva el contador para intentarlo en el siguiente guardado.
            prefs.edit().putInt(KEY_SAVES, saves).apply()
            preloadInterstitial()
            return
        }
        prefs.edit().putInt(KEY_SAVES, 0).apply()
        lastInterstitialAt = now
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = preloadInterstitial()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = preloadInterstitial()
        }
        // Un instante después de cerrar la pantalla de edición, para que la transición termine.
        Handler(Looper.getMainLooper()).postDelayed({
            if (!activity.isFinishing && !activity.isDestroyed) ad.show(activity)
        }, 350)
    }

    private companion object {
        const val SAVES_PER_INTERSTITIAL = 3
        const val MIN_INTERVAL_MS = 5 * 60 * 1000L
        const val KEY_SAVES = "saves_since_interstitial"
    }
}
