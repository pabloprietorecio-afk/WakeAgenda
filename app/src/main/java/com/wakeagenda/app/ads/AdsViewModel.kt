package com.wakeagenda.app.ads

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Acceso desde Compose al estado de anuncios, consentimiento y Premium. */
@HiltViewModel
class AdsViewModel @Inject constructor(
    private val ads: AdsManager,
) : ViewModel() {
    val adsEnabled: StateFlow<Boolean> = ads.adsEnabled
    val isPremium: StateFlow<Boolean> = ads.premium.isPremium
    val price: StateFlow<String?> = ads.premium.price
    val isAiPremium: StateFlow<Boolean> = ads.premium.isAiPremium
    val credits: StateFlow<Int> = ads.premium.credits
    val prices: StateFlow<PremiumPrices> = ads.premium.prices
    val status: StateFlow<PurchaseStatus> = ads.premium.status
    val diagnostic: StateFlow<String?> = ads.premium.diagnostic
    val privacyOptionsRequired: StateFlow<Boolean> = ads.consent.privacyOptionsRequired

    fun refreshPremium() = ads.premium.refresh()
    fun purchase(activity: android.app.Activity) = ads.premium.purchase(activity)
    fun purchase(activity: android.app.Activity, product: PremiumProduct) = ads.premium.purchase(activity, product)
    fun showPrivacyOptions(activity: android.app.Activity) = ads.consent.showPrivacyOptions(activity)
    fun onItemSaved(activity: android.app.Activity) = ads.onItemSaved(activity)
    fun onTriviaAnswered() = ads.onTriviaAnswered()
    fun onTriviaNext(activity: android.app.Activity?, onContinue: () -> Unit) =
        if (activity == null) onContinue() else ads.onTriviaNext(activity, onContinue)
}
