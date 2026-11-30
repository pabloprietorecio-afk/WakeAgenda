package com.wakeagenda.app.ads

import com.wakeagenda.app.i18n.tr
import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Estado de la última operación de compra, para mostrarlo en pantalla. */
sealed interface PurchaseStatus {
    data object Idle : PurchaseStatus
    data object Working : PurchaseStatus
    data object Pending : PurchaseStatus
    data object Cancelled : PurchaseStatus
    data class Error(val message: String) : PurchaseStatus
}

/** Lo que se puede comprar en la app. */
enum class PremiumProduct { NO_ADS, AI_MONTHLY, AI_YEARLY, PACK_100 }

/** Precios ya formateados por Google Play para el país del usuario; null si aún no se conocen. */
data class PremiumPrices(val noAds: String? = null, val monthly: String? = null, val yearly: String? = null, val pack: String? = null)

/**
 * Compras con Google Play Billing:
 *  - «Sin anuncios» ([PRODUCT_ID]): compra única. Quita los anuncios y abre lo Premium que no es IA (radio y TV
 *    internacionales…).
 *  - «Premium IA» ([SUBS_ID], planes [PLAN_MONTHLY] y [PLAN_YEARLY]): suscripción. Todo lo anterior más el asistente IA
 *    con cupo mensual amplio, más avisos inteligentes e ideas de regalo.
 *  - «100 preguntas» ([PACK_ID]): consumible. Suma preguntas al asistente para quien no quiere suscribirse.
 *
 * Se recuerda en el móvil para que funcione sin conexión; al conectar con Google Play se vuelve a comprobar (así se
 * detectan reembolsos y suscripciones caducadas).
 */
@Singleton
class PremiumManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : PurchasesUpdatedListener {

    private val prefs = context.getSharedPreferences("wakeagenda_premium", Context.MODE_PRIVATE)

    private var ownsNoAds = prefs.getBoolean(KEY_PREMIUM, false)
    private var subscribed = prefs.getBoolean(KEY_AI, false)

    /** Sin anuncios y funciones Premium (por la compra única o por la suscripción). */
    private val _isPremium = MutableStateFlow(ownsNoAds || subscribed)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    /** Suscripción Premium IA activa. */
    private val _isAiPremium = MutableStateFlow(subscribed)
    val isAiPremium: StateFlow<Boolean> = _isAiPremium.asStateFlow()

    /** Preguntas compradas en packs que quedan. */
    private val _credits = MutableStateFlow(prefs.getInt(KEY_CREDITS, 0))
    val credits: StateFlow<Int> = _credits.asStateFlow()

    private val _prices = MutableStateFlow(PremiumPrices())
    val prices: StateFlow<PremiumPrices> = _prices.asStateFlow()

    /** Precio de «Sin anuncios» (lo usaban las pantallas anteriores). */
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()

    private val _status = MutableStateFlow<PurchaseStatus>(PurchaseStatus.Idle)
    val status: StateFlow<PurchaseStatus> = _status.asStateFlow()

    private var inappDetails: Map<String, ProductDetails> = emptyMap()
    private var subsDetails: ProductDetails? = null

    private val _diagnostic = MutableStateFlow<String?>(null)
    /** Por qué no aparece el precio (código de Google Play), para poder localizar el fallo; null si todo va bien. */
    val diagnostic: StateFlow<String?> = _diagnostic.asStateFlow()

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    /** Gasta una pregunta de los packs; false si no quedan. */
    @Synchronized
    fun useCredit(): Boolean {
        val left = prefs.getInt(KEY_CREDITS, 0)
        if (left <= 0) return false
        prefs.edit().putInt(KEY_CREDITS, left - 1).apply()
        _credits.value = left - 1
        return true
    }

    /** Conecta con Google Play y refresca compras y precio. Se puede llamar varias veces. */
    fun connect() {
        if (client.isReady) {
            refresh()
            return
        }
        if (client.connectionState == BillingClient.ConnectionState.CONNECTING) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
                else _diagnostic.value = "Google Play Billing: ${result.responseCode} ${result.debugMessage}".trim()
            }

            override fun onBillingServiceDisconnected() {
                _diagnostic.value = "Google Play Billing desconectado"
                // Se reconecta la próxima vez que se llame a connect() (al abrir Premium o la app).
            }
        })
    }

    /** Vuelve a consultar compras («Restaurar compra») y precios. */
    fun refresh() {
        if (!client.isReady) {
            connect()
            return
        }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        ) { result, purchases ->
            // Respuesta fiable: si ya no hay compra (reembolso), se quita.
            if (result.responseCode == BillingClient.BillingResponseCode.OK) applyInapp(purchases, authoritative = true)
        }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),
        ) { result, purchases ->
            // Solo devuelve las suscripciones vigentes: si no está, ha caducado o se canceló y terminó el periodo.
            if (result.responseCode == BillingClient.BillingResponseCode.OK) applySubs(purchases, authoritative = true)
        }
        val inapp = listOf(PRODUCT_ID, PACK_ID).map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
        }
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(inapp).build()) { result, queryResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                inappDetails = queryResult.productDetailsList.associateBy { it.productId }
                val noAds = inappDetails[PRODUCT_ID]?.oneTimePurchaseOfferDetails?.formattedPrice
                _price.value = noAds
                _prices.value = _prices.value.copy(noAds = noAds, pack = inappDetails[PACK_ID]?.oneTimePurchaseOfferDetails?.formattedPrice)
                _diagnostic.value = if (noAds != null) null else {
                    val status = queryResult.unfetchedProductList.firstOrNull()?.statusCode
                    "Producto «$PRODUCT_ID» no encontrado en Google Play" + (status?.let { " (estado $it)" } ?: "")
                }
            } else {
                _diagnostic.value = "Consulta de productos: ${result.responseCode} ${result.debugMessage}".trim()
            }
        }
        val subs = QueryProductDetailsParams.Product.newBuilder().setProductId(SUBS_ID).setProductType(BillingClient.ProductType.SUBS).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(subs)).build()) { result, queryResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val d = queryResult.productDetailsList.firstOrNull()
                subsDetails = d
                _prices.value = _prices.value.copy(monthly = recurringPrice(d, PLAN_MONTHLY), yearly = recurringPrice(d, PLAN_YEARLY))
            }
        }
    }

    /** Precio que se repite de un plan (el último tramo: tras una prueba gratis o una oferta inicial). */
    private fun recurringPrice(d: ProductDetails?, plan: String): String? =
        d?.subscriptionOfferDetails?.firstOrNull { it.basePlanId == plan && it.offerId == null }
            ?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice

    /** Abre la hoja de pago de Google Play para [product]. */
    fun purchase(activity: Activity, product: PremiumProduct = PremiumProduct.NO_ADS) {
        val params: BillingFlowParams.ProductDetailsParams? = when (product) {
            PremiumProduct.NO_ADS -> inappDetails[PRODUCT_ID]?.let { BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(it).build() }
            PremiumProduct.PACK_100 -> inappDetails[PACK_ID]?.let { BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(it).build() }
            PremiumProduct.AI_MONTHLY, PremiumProduct.AI_YEARLY -> subsDetails?.let { d ->
                val plan = if (product == PremiumProduct.AI_MONTHLY) PLAN_MONTHLY else PLAN_YEARLY
                val offers = d.subscriptionOfferDetails.orEmpty().filter { it.basePlanId == plan }
                // Si Google ofrece a este usuario una oferta (prueba gratis…), se usa; si no, el plan base.
                val offer = offers.firstOrNull { it.offerId != null } ?: offers.firstOrNull()
                offer?.let { BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(it.offerToken).build() }
            }
        }
        if (!client.isReady || params == null) {
            _status.value = PurchaseStatus.Error(tr(
                "Google Play no está disponible ahora. Inténtalo de nuevo en unos segundos.",
                "Google Play isn't available right now. Try again in a few seconds.",
                "Google Play n’est pas disponible pour le moment. Réessaie dans quelques secondes.",
                "Google Play ist gerade nicht verfügbar. Versuche es in ein paar Sekunden erneut.",
                "Google Play non è disponibile al momento. Riprova tra qualche secondo.",
                "現在 Google Play を利用できません。数秒後にもう一度お試しください。",
            ))
            connect()
            return
        }
        _status.value = PurchaseStatus.Working
        val result = client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params)).build())
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _status.value = PurchaseStatus.Error(tr(
                "No se pudo abrir el pago (código ${result.responseCode}).",
                "Could not open the payment (code ${result.responseCode}).",
                "Impossible d’ouvrir le paiement (code ${result.responseCode}).",
                "Die Zahlung konnte nicht geöffnet werden (Code ${result.responseCode}).",
                "Impossibile aprire il pagamento (codice ${result.responseCode}).",
                "支払い画面を開けませんでした（コード ${result.responseCode}）。",
            ))
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                _status.value = PurchaseStatus.Idle
                applyInapp(purchases.orEmpty(), authoritative = false)
                applySubs(purchases.orEmpty(), authoritative = false)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> _status.value = PurchaseStatus.Cancelled
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                _status.value = PurchaseStatus.Idle
                refresh()
            }
            else -> _status.value = PurchaseStatus.Error(tr(
                "No se completó la compra (código ${result.responseCode}).",
                "The purchase was not completed (code ${result.responseCode}).",
                "L’achat n’a pas abouti (code ${result.responseCode}).",
                "Der Kauf wurde nicht abgeschlossen (Code ${result.responseCode}).",
                "L’acquisto non è stato completato (codice ${result.responseCode}).",
                "購入は完了しませんでした（コード ${result.responseCode}）。",
            ))
        }
    }

    private fun acknowledge(purchases: List<Purchase>) {
        purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach { purchase ->
            // Google reembolsa automáticamente las compras no confirmadas en 3 días.
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build(),
            ) { /* si falla, se reintenta en el siguiente refresh() */ }
        }
    }

    private fun applyInapp(purchases: List<Purchase>, authoritative: Boolean) {
        val noAds = purchases.filter { PRODUCT_ID in it.products }
        val packs = purchases.filter { PACK_ID in it.products }
        if ((noAds + packs).any { it.purchaseState == Purchase.PurchaseState.PENDING }) _status.value = PurchaseStatus.Pending
        acknowledge(noAds)
        val bought = noAds.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        when {
            bought -> setNoAds(true)
            authoritative -> setNoAds(false)
        }
        packs.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach(::creditPack)
    }

    /** Suma las preguntas del pack (una sola vez por compra) y lo consume para que se pueda volver a comprar. */
    @Synchronized
    private fun creditPack(purchase: Purchase) {
        val credited = prefs.getStringSet(KEY_CREDITED, emptySet()).orEmpty()
        if (purchase.purchaseToken !in credited) {
            val total = prefs.getInt(KEY_CREDITS, 0) + PACK_QUESTIONS * purchase.quantity.coerceAtLeast(1)
            prefs.edit()
                .putInt(KEY_CREDITS, total)
                .putStringSet(KEY_CREDITED, (credited + purchase.purchaseToken).toList().takeLast(50).toSet())
                .apply()
            _credits.value = total
        }
        client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { _, _ ->
            // Si falla, la compra vuelve en el siguiente refresh() y se reintenta (sin sumar dos veces).
        }
    }

    private fun applySubs(purchases: List<Purchase>, authoritative: Boolean) {
        val mine = purchases.filter { SUBS_ID in it.products }
        acknowledge(mine)
        val active = mine.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        when {
            active -> setSubscribed(true)
            authoritative -> setSubscribed(false)
        }
    }

    private fun setNoAds(value: Boolean) {
        ownsNoAds = value
        prefs.edit().putBoolean(KEY_PREMIUM, value).apply()
        _isPremium.value = ownsNoAds || subscribed
    }

    private fun setSubscribed(value: Boolean) {
        subscribed = value
        prefs.edit().putBoolean(KEY_AI, value).apply()
        _isAiPremium.value = value
        _isPremium.value = ownsNoAds || subscribed
    }

    companion object {
        /** ID del producto de pago único en Play Console. */
        const val PRODUCT_ID = "premium_sin_anuncios"
        /** Suscripción Premium IA y sus planes base (Play Console > Suscripciones). */
        const val SUBS_ID = "premium_ia"
        const val PLAN_MONTHLY = "mensual"
        const val PLAN_YEARLY = "anual"
        /** Pack consumible de preguntas (Play Console > Productos de un solo pago). */
        const val PACK_ID = "preguntas_100"
        const val PACK_QUESTIONS = 100
        private const val KEY_PREMIUM = "is_premium"
        private const val KEY_AI = "is_ai_premium"
        private const val KEY_CREDITS = "ai_credits"
        private const val KEY_CREDITED = "credited_tokens"
    }
}
