package com.wakeagenda.app.ads

import com.wakeagenda.app.BuildConfig

/** Identificadores de unidades de anuncio. Por defecto son los de PRUEBA de Google (ver app/build.gradle.kts). */
object AdIds {
    val banner: String get() = BuildConfig.ADMOB_BANNER_ID
    val interstitial: String get() = BuildConfig.ADMOB_INTERSTITIAL_ID
    val native: String get() = BuildConfig.ADMOB_NATIVE_ID
}
