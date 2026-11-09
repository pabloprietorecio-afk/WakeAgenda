package com.wakeagenda.app.ads

import com.wakeagenda.app.BuildConfig

/** Identificadores de unidades de anuncio. Por defecto son los de PRUEBA de Google (ver app/build.gradle.kts). */
object AdIds {
    val banner: String get() = BuildConfig.ADMOB_BANNER_ID
    val interstitial: String get() = BuildConfig.ADMOB_INTERSTITIAL_ID
    val native: String get() = BuildConfig.ADMOB_NATIVE_ID
    val appOpen: String get() = BuildConfig.ADMOB_APP_OPEN_ID

    /**
     * El anuncio nativo de PRUEBA de Google muestra un aviso («native ad validator») por encima de la app
     * que tapa la barra inferior. Por eso solo se muestra el nativo cuando hay un ID real.
     */
    val nativeEnabled: Boolean get() = !native.startsWith("ca-app-pub-3940256099942544")
}
