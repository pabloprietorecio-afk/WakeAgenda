package com.wakeagenda.app.ads

import com.wakeagenda.app.analytics.Analytics
import com.wakeagenda.app.i18n.tr
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

private tailrec fun Context.adActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.adActivity()
    else -> null
}

/** Margen alrededor del banner (enlace «Quitar anuncios» incluido). */
private const val BANNER_MARGIN_DP = 34

/**
 * Banner adaptativo anclado: ocupa todo el ancho de la pantalla con el alto que Google elige para ese móvil (suele
 * rendir más que el 320×50 fijo). Mismo tamaño en toda la app.
 */
fun bannerAdSize(context: Context): AdSize {
    val metrics = context.resources.displayMetrics
    val widthDp = (metrics.widthPixels / metrics.density).toInt()
    return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
}

/** Alto que ocupa el banner con sus márgenes. Se reserva solo cuando el anuncio ya se ha cargado. */
fun bannerSlotDp(context: Context): Int = bannerAdSize(context).height + BANNER_MARGIN_DP

/**
 * Banner adaptativo con reintento en tamaño estándar; [visible] solo lo muestra u oculta
 * (y pausa su refresco al ocultarlo). Avisa con [onLoadedChange] para reservar espacio solo si hay anuncio.
 */
@Composable
fun BannerAd(
    visible: Boolean,
    onLoadedChange: (Boolean) -> Unit,
    onRemoveAds: () -> Unit = {},
    showRemoveLink: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // El banner adaptativo se pide con el ancho real del hueco: si fuera más ancho que su sitio no se vería entero
        // (y AdMob lo cuenta como anuncio mal colocado).
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val widthDp = maxWidth.value.toInt()
            val host = context.adActivity() ?: return@BoxWithConstraints
            if (widthDp <= 0) return@BoxWithConstraints
            val notify by androidx.compose.runtime.rememberUpdatedState(onLoadedChange)
            var failures by remember(host, widthDp) { mutableStateOf(0) }
            var attempt by remember(host, widthDp) { mutableStateOf(0) }
            var waiting by remember(host, widthDp) { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(waiting, visible, host, widthDp) {
                if (waiting && visible) {
                    kotlinx.coroutines.delay(MediationPolicy.retryMs(failures))
                    waiting = false
                    attempt++
                }
            }
            androidx.compose.runtime.key(host, widthDp, attempt) {
                val adView = remember {
                    AdView(host).apply {
                        val adaptive = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(host, widthDp)
                        val standard = when (MediationPolicy.fallbackWidth(widthDp, failures)) {
                            728 -> AdSize.LEADERBOARD
                            320 -> AdSize.BANNER
                            else -> null
                        }
                        setAdSize(standard?.takeIf { it.height <= adaptive.height } ?: adaptive)
                        adUnitId = AdIds.banner
                        val analytics = Analytics(context.applicationContext)
                        setOnPaidEventListener { analytics.adImpression("banner", it) }
                    }
                }
                DisposableEffect(adView) {
                    var disposed = false
                    adView.adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            if (disposed) return
                            failures = 0
                            waiting = false
                            notify(true)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            if (disposed || waiting) return
                            notify(false)
                            failures++
                            waiting = true
                            if (com.wakeagenda.app.BuildConfig.DEBUG) {
                                android.util.Log.d("WakeAds", "Banner ${adView.adSize}: ${error.code}")
                                error.responseInfo?.adapterResponses?.forEach {
                                    android.util.Log.d("WakeAds", "${it.adapterClassName}: ${it.adError?.code}")
                                }
                            }
                        }
                    }
                    onDispose {
                        disposed = true
                        adView.destroy()
                    }
                }
                var requested by remember { mutableStateOf(false) }
                DisposableEffect(adView, visible) {
                    if (visible && !host.isDestroyed && !host.isFinishing) {
                        adView.resume()
                        if (!requested) {
                            requested = true
                            adView.loadAd(AdRequest.Builder().build())
                        }
                    } else adView.pause()
                    onDispose { }
                }
                AndroidView(
                    factory = { adView },
                    update = { it.visibility = if (visible) View.VISIBLE else View.GONE },
                )
            }
        }
        if (visible && showRemoveLink) RemoveAdsLink(onRemoveAds)
    }
}

/**
 * Anuncio nativo con el aspecto de una tarjeta de la app (claro/oscuro). Siempre lleva la etiqueta
 * «Anuncio» y un botón grande de acción, como exige la política de AdMob.
 */
@Composable
fun NativeAdCard(modifier: Modifier = Modifier, onRemoveAds: () -> Unit = {}) {
    val context = LocalContext.current.adActivity() ?: return
    var nativeAd by remember(context) { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(context) {
        var disposed = false
        val loader = AdLoader.Builder(context, AdIds.native)
            .forNativeAd { ad ->
                ad.setOnPaidEventListener {
                    Analytics(context.applicationContext).adImpression("native", it)
                }
                if (disposed) {
                    ad.destroy()
                } else {
                    nativeAd?.destroy()
                    nativeAd = ad
                }
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) { /* sin anuncio: no se muestra nada */ }
            })
            .build()
        loader.loadAd(AdRequest.Builder().build())
        onDispose {
            disposed = true
            nativeAd?.destroy()
            nativeAd = null
        }
    }

    val ad = nativeAd ?: return
    val scheme = MaterialTheme.colorScheme
    val palette = NativePalette(
        card = scheme.surface.toArgb(),
        title = scheme.onSurface.toArgb(),
        body = scheme.onSurfaceVariant.toArgb(),
        accent = scheme.primary.toArgb(),
        onAccent = Color.White.toArgb(),
    )
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        androidx.compose.runtime.key(palette) {
            AndroidView(
                factory = { ctx -> buildNativeView(ctx, palette) },
                update = { view -> bindNative(view, ad) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        RemoveAdsLink(onRemoveAds)
    }
}

/** Enlace discreto que lleva a la pantalla Premium. */
@Composable
private fun RemoveAdsLink(onClick: () -> Unit) {
    Text(
        text = tr("Quitar anuncios", "Remove ads", "Supprimer les pubs", "Werbung entfernen", "Rimuovi gli annunci", "広告を削除"),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private data class NativePalette(val card: Int, val title: Int, val body: Int, val accent: Int, val onAccent: Int)

private fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

private fun rounded(color: Int, radiusPx: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radiusPx.toFloat()
}

private fun buildNativeView(ctx: Context, p: NativePalette): NativeAdView {
    val badge = TextView(ctx).apply {
        text = tr("Anuncio", "Ad", "Annonce", "Anzeige", "Annuncio", "広告")
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(p.onAccent)
        setTypeface(typeface, Typeface.BOLD)
        background = rounded(p.accent, ctx.dp(8))
        setPadding(ctx.dp(8), ctx.dp(2), ctx.dp(8), ctx.dp(2))
    }
    val headline = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        setTextColor(p.title)
        setTypeface(typeface, Typeface.BOLD)
        maxLines = 2
    }
    val bodyText = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(p.body)
        maxLines = 3
    }
    val media = MediaView(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(170)).apply {
            topMargin = ctx.dp(12)
        }
    }
    val cta = Button(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        setTextColor(p.onAccent)
        setTypeface(typeface, Typeface.BOLD)
        isAllCaps = false
        background = rounded(p.accent, ctx.dp(28))
        minimumHeight = ctx.dp(56)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(56)).apply {
            topMargin = ctx.dp(12)
        }
    }

    val content = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.dp(18), ctx.dp(16), ctx.dp(18), ctx.dp(18))
        background = rounded(p.card, ctx.dp(28))
        addView(badge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(headline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(8) })
        addView(bodyText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(4) })
        addView(media)
        addView(cta)
        gravity = Gravity.START
    }

    return NativeAdView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        addView(content)
        headlineView = headline
        bodyView = bodyText
        mediaView = media
        callToActionView = cta
        tag = null
    }
}

private fun bindNative(view: NativeAdView, ad: NativeAd) {
    if (view.tag === ad) return
    (view.headlineView as TextView).text = ad.headline
    (view.bodyView as TextView).apply {
        text = ad.body
        visibility = if (ad.body.isNullOrBlank()) View.GONE else View.VISIBLE
    }
    (view.callToActionView as Button).apply {
        text = ad.callToAction
        visibility = if (ad.callToAction.isNullOrBlank()) View.GONE else View.VISIBLE
    }
    view.mediaView?.let { media ->
        val content = ad.mediaContent
        if (content != null) {
            media.mediaContent = content
            media.visibility = View.VISIBLE
        } else {
            media.visibility = View.GONE
        }
    }
    view.setNativeAd(ad)
    view.tag = ad
}
