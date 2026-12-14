package com.wakeagenda.app.analytics

import android.content.Context
import android.os.Bundle
import com.google.android.gms.ads.AdValue
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Señal post-instalación para Google Ads (ver docs/ANALYTICS.md).
 *
 * Si la app aún no está registrada en Firebase (falta app/google-services.json), FirebaseApp no se
 * inicializa y todo esto es un no-op: la app funciona igual y no se envía nada.
 *
 * Consentimiento: el manifiesto declara Consent Mode denegado por defecto y [ConsentManager]
 * concede o deniega según el consentimiento UMP. Nunca se envía contenido de alarmas ni agenda.
 */
@Singleton
class Analytics @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val firebase: FirebaseAnalytics?
        get() = if (FirebaseApp.getApps(context).isEmpty()) {
            null
        } else {
            FirebaseAnalytics.getInstance(context)
        }

    /** Concede o deniega el almacenamiento de Analytics y de publicidad (Consent Mode). */
    fun setConsent(granted: Boolean) {
        val status = if (granted) {
            FirebaseAnalytics.ConsentStatus.GRANTED
        } else {
            FirebaseAnalytics.ConsentStatus.DENIED
        }
        firebase?.setConsent(
            mapOf(
                FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to status,
                FirebaseAnalytics.ConsentType.AD_STORAGE to status,
                FirebaseAnalytics.ConsentType.AD_USER_DATA to status,
                FirebaseAnalytics.ConsentType.AD_PERSONALIZATION to status,
            ),
        )
    }

    /**
     * Al guardar una alarma: `alarma_guardada` siempre y `primera_alarma` una sola vez en la vida
     * de la instalación (la conversión de activación para pujar en Google Ads).
     */
    fun alarmaGuardada() {
        val analytics = firebase ?: return
        analytics.logEvent("alarma_guardada", null)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_PRIMERA_ALARMA, false)) {
            prefs.edit().putBoolean(KEY_PRIMERA_ALARMA, true).apply()
            analytics.logEvent("primera_alarma", null)
        }
    }

    /**
     * Impresión de anuncio con su valor real (callback onPaidEvent de AdMob), para que Google Ads
     * pueda optimizar por valor y no solo por instalaciones.
     */
    fun adImpression(format: String, adValue: AdValue) {
        val analytics = firebase ?: return
        val params = Bundle().apply {
            putString(FirebaseAnalytics.Param.AD_PLATFORM, "AdMob")
            putString(FirebaseAnalytics.Param.AD_FORMAT, format)
            putString(FirebaseAnalytics.Param.CURRENCY, adValue.currencyCode)
            putDouble(FirebaseAnalytics.Param.VALUE, adValue.valueMicros / 1_000_000.0)
        }
        analytics.logEvent(FirebaseAnalytics.Event.AD_IMPRESSION, params)
    }

    private companion object {
        const val PREFS = "wakeagenda_analytics"
        const val KEY_PRIMERA_ALARMA = "primera_alarma_registrada"
    }
}
