package com.wakeagenda.app.ads

import android.app.Activity
import android.content.Context
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Consentimiento de privacidad (RGPD) con el SDK UMP de Google.
 *
 * En el Espacio Económico Europeo, Reino Unido y Suiza hay que informar al usuario y pedir su
 * consentimiento antes de pedir anuncios. El mensaje se diseña en AdMob > Privacidad y mensajes.
 */
@Singleton
class ConsentManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val info: ConsentInformation get() = UserMessagingPlatform.getConsentInformation(context)

    // Si en una sesión anterior ya se pudo pedir anuncios, se puede seguir sin esperar al formulario.
    private val _canRequestAds = MutableStateFlow(info.canRequestAds())
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(isPrivacyOptionsRequired())
    /** true si hay que ofrecer al usuario un acceso para cambiar su consentimiento. */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    @Volatile private var gathering = false

    /** Pide la información de consentimiento y, si hace falta, muestra el formulario. Llamar desde MainActivity. */
    fun gather(activity: Activity, onDone: () -> Unit = {}) {
        if (gathering) return
        gathering = true
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    finish(onDone)
                }
            },
            { finish(onDone) },
        )
    }

    /** Abre de nuevo el formulario para que el usuario cambie o retire su consentimiento. */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { refresh() }
    }

    private fun finish(onDone: () -> Unit) {
        gathering = false
        refresh()
        onDone()
    }

    private fun refresh() {
        _canRequestAds.value = info.canRequestAds()
        _privacyOptionsRequired.value = isPrivacyOptionsRequired()
    }

    private fun isPrivacyOptionsRequired() =
        info.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
}
