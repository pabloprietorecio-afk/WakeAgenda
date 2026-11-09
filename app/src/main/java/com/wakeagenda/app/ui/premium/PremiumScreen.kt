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
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(
                    "Volver",
                    "Back",
                    "Retour",
                    "Zurück",
                    "Indietro",
                    "戻る",
                ), modifier = Modifier.size(30.dp))
            }
            Text("Premium", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }

        SoftCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                IconBadge(Icons.Rounded.WorkspacePremium, tint = Amber, background = OrangeSoft, size = 88.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    if (isPremium) tr(
                        "Ya eres Premium",
                        "You're Premium",
                        "Tu es Premium",
                        "Du bist Premium",
                        "Sei Premium",
                        "Premium 会員です",
                    ) else tr(
                        "WakeAgenda sin anuncios",
                        "WakeAgenda without ads",
                        "WakeAgenda sans pub",
                        "WakeAgenda ohne Werbung",
                        "WakeAgenda senza annunci",
                        "広告なしの WakeAgenda",
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isPremium) tr(
                        "Gracias por apoyar WakeAgenda.",
                        "Thank you for supporting WakeAgenda.",
                        "Merci de soutenir WakeAgenda.",
                        "Danke, dass du WakeAgenda unterstützt.",
                        "Grazie per il tuo sostegno a WakeAgenda.",
                        "WakeAgenda を応援していただきありがとうございます。",
                    ) else tr(
                        "Disfruta la app sin interrupciones.",
                        "Enjoy the app without interruptions.",
                        "Profite de l’appli sans interruption.",
                        "Genieße die App ohne Unterbrechungen.",
                        "Goditi l’app senza interruzioni.",
                        "中断なしでアプリをお楽しみください。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        SoftCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Benefit(Icons.Rounded.Block, tr(
                    "Sin banners ni pantallas de anuncio",
                    "No banners or ad screens",
                    "Ni bannières ni écrans publicitaires",
                    "Keine Banner oder Werbebildschirme",
                    "Niente banner né schermate pubblicitarie",
                    "バナーも全画面広告もなし",
                ))
                Benefit(Icons.Rounded.Payments, tr(
                    "Pago único: sin suscripción ni renovaciones",
                    "One-time payment: no subscription or renewals",
                    "Paiement unique\u00A0: sans abonnement ni renouvellement",
                    "Einmalzahlung: kein Abo, keine Verlängerung",
                    "Pagamento unico: nessun abbonamento né rinnovo",
                    "1 回払い：定期購読も更新もなし",
                ))
                Benefit(Icons.Rounded.AlarmOn, tr(
                    "Las alarmas nunca llevan anuncios, ni con la versión gratuita",
                    "Alarms never show ads, not even in the free version",
                    "Les alarmes n’affichent jamais de pub, même dans la version gratuite",
                    "Beim Wecker gibt es nie Werbung, auch nicht in der kostenlosen Version",
                    "Le sveglie non mostrano mai annunci, nemmeno nella versione gratuita",
                    "アラームには無料版でも広告が表示されません",
                ))
                Benefit(Icons.Rounded.Radio, tr(
                    "Radio internacional y las emisoras de cualquier país",
                    "International radio and stations from any country",
                    "Radio internationale et stations de n’importe quel pays",
                    "Internationales Radio und Sender aus jedem Land",
                    "Radio internazionale ed emittenti di qualsiasi paese",
                    "海外のラジオとあらゆる国の放送局",
                ))
                Benefit(Icons.Rounded.Public, tr(
                    "Canales de TV internacionales (Europa, América, Asia, África…)",
                    "International TV channels (Europe, America, Asia, Africa…)",
                    "Chaînes de TV internationales (Europe, Amérique, Asie, Afrique…)",
                    "Internationale TV-Sender (Europa, Amerika, Asien, Afrika …)",
                    "Canali TV internazionali (Europa, America, Asia, Africa…)",
                    "海外のテレビチャンネル（ヨーロッパ、アメリカ、アジア、アフリカなど）",
                ))
                Benefit(Icons.Rounded.Favorite, tr(
                    "Ayudas a que WakeAgenda siga mejorando",
                    "You help WakeAgenda keep improving",
                    "Tu aides WakeAgenda à continuer de s’améliorer",
                    "Du hilfst WakeAgenda, sich weiter zu verbessern",
                    "Aiuti WakeAgenda a continuare a migliorare",
                    "WakeAgenda の改善を支えられます",
                ))
            }
        }

        if (!isPremium) {
            BigButton(
                text = price?.let { tr(
                    "Quitar anuncios · $it",
                    "Remove ads · $it",
                    "Supprimer les pubs · $it",
                    "Werbung entfernen · $it",
                    "Rimuovi gli annunci · $it",
                    "広告を削除 · ${it}",
                ) } ?: tr(
                    "Cargando precio…",
                    "Loading price…",
                    "Chargement du prix…",
                    "Preis wird geladen …",
                    "Caricamento del prezzo…",
                    "価格を読み込み中…",
                ),
                onClick = { activity?.let(viewModel::purchase) },
                icon = Icons.Rounded.WorkspacePremium,
                style = ButtonStyle.Orange,
                enabled = price != null && status != PurchaseStatus.Working && activity != null,
                modifier = Modifier.fillMaxWidth(),
            )
            BigButton(
                text = tr("Restaurar compra", "Restore purchase", "Restaurer l’achat", "Kauf wiederherstellen", "Ripristina acquisto", "購入を復元"),
                onClick = viewModel::refreshPremium,
                style = ButtonStyle.Soft,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val message = when (val s = status) {
            PurchaseStatus.Pending -> tr(
                "Tu pago está pendiente. Premium se activará cuando Google Play lo confirme.",
                "Your payment is pending. Premium will activate when Google Play confirms it.",
                "Ton paiement est en attente. Premium s’activera quand Google Play le confirmera.",
                "Deine Zahlung steht noch aus. Premium wird aktiviert, sobald Google Play sie bestätigt.",
                "Il tuo pagamento è in sospeso. Premium si attiverà quando Google Play lo confermerà.",
                "お支払いが保留中です。Google Play が確認すると Premium が有効になります。",
            )
            PurchaseStatus.Cancelled -> tr(
                "Compra cancelada. No se ha cobrado nada.",
                "Purchase cancelled. You have not been charged.",
                "Achat annulé. Aucun montant ne t’a été débité.",
                "Kauf abgebrochen. Dir wurde nichts berechnet.",
                "Acquisto annullato. Non ti è stato addebitato nulla.",
                "購入をキャンセルしました。請求はされていません。",
            )
            is PurchaseStatus.Error -> s.message
            else -> if (!isPremium && price == null) tr(
                "Si el precio no aparece, comprueba tu conexión y que Google Play esté disponible.",
                "If the price doesn't appear, check your connection and that Google Play is available.",
                "Si le prix n’apparaît pas, vérifie ta connexion et que Google Play est disponible.",
                "Wenn der Preis nicht erscheint, prüfe deine Verbindung und ob Google Play verfügbar ist.",
                "Se il prezzo non appare, controlla la connessione e che Google Play sia disponibile.",
                "価格が表示されない場合は、接続と Google Play が利用できるかを確認してください。",
            ) else null
        }
        val diagnostic by viewModel.diagnostic.collectAsStateWithLifecycle()
        if (!isPremium && price == null && diagnostic != null) {
            Text(
                tr("Detalle técnico: ", "Technical detail: ", "Détail technique : ", "Technische Details: ", "Dettaglio tecnico: ", "技術的な詳細：") + diagnostic,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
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
