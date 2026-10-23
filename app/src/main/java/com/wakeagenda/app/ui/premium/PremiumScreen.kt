package com.wakeagenda.app.ui.premium

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ads.PurchaseStatus
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft

/** Pantalla de WakeAgenda Premium: compra única «Sin anuncios». */
@Composable
fun PremiumScreen(onBack: () -> Unit, viewModel: AdsViewModel = hiltViewModel()) {
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val price by viewModel.price.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()

    // Al abrir la pantalla se refrescan precio y compras (por si se compró en otro móvil).
    LaunchedEffect(Unit) { viewModel.refreshPremium() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .scrollWithBar()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Volver", "Back"), modifier = Modifier.size(30.dp))
            }
            Text("Premium", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }

        SoftCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                IconBadge(Icons.Rounded.WorkspacePremium, tint = Amber, background = OrangeSoft, size = 88.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    if (isPremium) tr("Ya eres Premium", "You're Premium") else tr("WakeAgenda sin anuncios", "WakeAgenda without ads"),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isPremium) tr("Gracias por apoyar WakeAgenda.", "Thank you for supporting WakeAgenda.") else tr("Disfruta la app sin interrupciones.", "Enjoy the app without interruptions."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        SoftCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Benefit(Icons.Rounded.Block, tr("Sin banners ni pantallas de anuncio", "No banners or ad screens"))
                Benefit(Icons.Rounded.Payments, tr("Pago único: sin suscripción ni renovaciones", "One-time payment: no subscription or renewals"))
                Benefit(Icons.Rounded.AlarmOn, tr("Las alarmas nunca llevan anuncios, ni con la versión gratuita", "Alarms never show ads, not even in the free version"))
                Benefit(Icons.Rounded.Favorite, tr("Ayudas a que WakeAgenda siga mejorando", "You help WakeAgenda keep improving"))
            }
        }

        if (!isPremium) {
            BigButton(
                text = price?.let { tr("Quitar anuncios · $it", "Remove ads · $it") } ?: tr("Cargando precio…", "Loading price…"),
                onClick = { activity?.let(viewModel::purchase) },
                icon = Icons.Rounded.WorkspacePremium,
                style = ButtonStyle.Orange,
                enabled = price != null && status != PurchaseStatus.Working && activity != null,
                modifier = Modifier.fillMaxWidth(),
            )
            BigButton(
                text = tr("Restaurar compra", "Restore purchase"),
                onClick = viewModel::refreshPremium,
                style = ButtonStyle.Soft,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val message = when (val s = status) {
            PurchaseStatus.Pending -> tr("Tu pago está pendiente. Premium se activará cuando Google Play lo confirme.", "Your payment is pending. Premium will activate when Google Play confirms it.")
            PurchaseStatus.Cancelled -> tr("Compra cancelada. No se ha cobrado nada.", "Purchase cancelled. You have not been charged.")
            is PurchaseStatus.Error -> s.message
            else -> if (!isPremium && price == null) tr("Si el precio no aparece, comprueba tu conexión y que Google Play esté disponible.", "If the price doesn't appear, check your connection and that Google Play is available.") else null
        }
        if (message != null) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Benefit(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Orange, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

internal fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
