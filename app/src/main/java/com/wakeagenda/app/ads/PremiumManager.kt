package com.wakeagenda.app.ads

import com.wakeagenda.app.i18n.tr
import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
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

/**
 * Versión Premium («Sin anuncios») como compra única con Google Play Billing.
 *
 * El producto debe crearse en Play Console > Monetizar > Productos > Productos de un solo pago
 * con el ID [PRODUCT_ID]. Se recuerda el resultado en el móvil para que Premium funcione sin
 * conexión; al conectar con Google Play se vuelve a comprobar (así se detectan reembolsos).
 */
@Singleton
class PremiumManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : PurchasesUpdatedListener {

    private val prefs = context.getSharedPreferences("wakeagenda_premium", Context.MODE_PRIVATE)

    private val _isPremium = MutableStateFlow(prefs.getBoolean(KEY_PREMIUM, false))
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    /** Precio ya formateado por Google Play para el país del usuario (p. ej. «2,99 €»). */
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()

    private val _status = MutableStateFlow<PurchaseStatus>(PurchaseStatus.Idle)
    val status: StateFlow<PurchaseStatus> = _status.asStateFlow()

    private var details: ProductDetails? = null

    private val _diagnostic = MutableStateFlow<String?>(null)
    /** Por qué no aparece el precio (código de Google Play), para poder localizar el fallo; null si todo va bien. */
    val diagnostic: StateFlow<String?> = _diagnostic.asStateFlow()

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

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

    /** Vuelve a consultar compras (botón «Restaurar compra») y el precio. */
    fun refresh() {
        if (!client.isReady) {
            connect()
            return
        }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                // Respuesta fiable: si ya no hay compra (reembolso), se quita Premium.
                applyPurchases(purchases, authoritative = true)
            }
        }
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        client.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build(),
        ) { result, queryResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                details = queryResult.productDetailsList.firstOrNull()
                _price.value = details?.oneTimePurchaseOfferDetails?.formattedPrice
                _diagnostic.value = when {
                    _price.value != null -> null
                    details == null -> {
                        val status = queryResult.unfetchedProductList.firstOrNull()?.statusCode
                        "Producto «$PRODUCT_ID» no encontrado en Google Play" + (status?.let { " (estado $it)" } ?: "")
                    }
                    else -> "El producto «$PRODUCT_ID» no tiene precio de compra única"
                }
            } else {
                _diagnostic.value = "Consulta del producto: ${result.responseCode} ${result.debugMessage}".trim()
            }
        }
    }

    /** Abre la hoja de pago de Google Play. */
    fun purchase(activity: Activity) {
        val product = details
        if (!client.isReady || product == null) {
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
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build()),
            )
            .build()
        _status.value = PurchaseStatus.Working
        val result = client.launchBillingFlow(activity, params)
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
                applyPurchases(purchases.orEmpty(), authoritative = false)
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

    private fun applyPurchases(purchases: List<Purchase>, authoritative: Boolean) {
        val mine = purchases.filter { PRODUCT_ID in it.products }
        val bought = mine.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        if (mine.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
            _status.value = PurchaseStatus.Pending
        }
        bought.filter { !it.isAcknowledged }.forEach { purchase ->
            // Google reembolsa automáticamente las compras no confirmadas en 3 días.
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build(),
            ) { /* si falla, se reintenta en el siguiente refresh() */ }
        }
        when {
            bought.isNotEmpty() -> setPremium(true)
            authoritative -> setPremium(false)
        }
    }

    private fun setPremium(value: Boolean) {
        prefs.edit().putBoolean(KEY_PREMIUM, value).apply()
        _isPremium.value = value
    }

    companion object {
        /** ID del producto de pago único en Play Console. */
        const val PRODUCT_ID = "premium_sin_anuncios"
        private const val KEY_PREMIUM = "is_premium"
    }
}
