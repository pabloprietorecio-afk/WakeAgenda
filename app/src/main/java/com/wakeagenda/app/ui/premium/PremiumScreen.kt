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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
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

private enum class PremiumOption { NO_ADS, AI, PACK }

/** Las tres compras se muestran juntas; el detalle se consulta en un diálogo. */
@Composable
fun PremiumScreen(onBack: () -> Unit, viewModel: AdsViewModel = hiltViewModel()) {
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val aiPremium by viewModel.isAiPremium.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    var selected by rememberSaveable { mutableStateOf<PremiumOption?>(null) }
    val purple = com.wakeagenda.app.ui.components.AiPurple
    val packSize = com.wakeagenda.app.ads.PremiumManager.PACK_QUESTIONS
    val loading = tr("Cargando precio…", "Loading price…", "Chargement du prix…", "Preis wird geladen …", "Caricamento del prezzo…", "価格を読み込み中…")
    val active = tr("Activo", "Active", "Actif", "Aktiv", "Attivo", "有効")
    val aiTitle = "Premium IA"
    val adsTitle = tr("WakeAgenda sin anuncios", "WakeAgenda without ads", "WakeAgenda sans pub", "WakeAgenda ohne Werbung", "WakeAgenda senza annunci", "広告なしの WakeAgenda")
    val packTitle = tr("$packSize preguntas al asistente", "$packSize assistant questions", "$packSize questions à l’assistant", "$packSize Fragen an den Assistenten", "$packSize domande all’assistente", "アシスタントへの質問 $packSize 回")

    LaunchedEffect(Unit) { viewModel.refreshPremium() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().scrollWithBar().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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

        PremiumOptionRow(
            title = adsTitle,
            subtitle = if (isPremium) active else prices.noAds?.let {
                tr("$it · Pago único", "$it · One-time payment", "$it · Paiement unique", "$it · Einmalzahlung", "$it · Pagamento unico", "$it · 1 回払い")
            } ?: loading,
            icon = Icons.Rounded.WorkspacePremium,
            tint = Amber,
            onClick = { selected = PremiumOption.NO_ADS },
        )
        PremiumOptionRow(
            title = aiTitle,
            subtitle = if (aiPremium) active else prices.monthly?.let {
                tr("$it al mes", "$it / month", "$it par mois", "$it / Monat", "$it al mese", "月額 $it")
            } ?: prices.yearly?.let {
                tr("$it al año", "$it / year", "$it par an", "$it / Jahr", "$it all’anno", "年額 $it")
            } ?: loading,
            icon = Icons.Rounded.AutoAwesome,
            tint = purple,
            highlighted = true,
            onClick = { selected = PremiumOption.AI },
        )
        PremiumOptionRow(
            title = packTitle,
            subtitle = listOfNotNull(
                prices.pack ?: loading,
                tr("Sin suscripción", "No subscription", "Sans abonnement", "Ohne Abo", "Senza abbonamento", "サブスクなし"),
                if (credits > 0) tr("$credits disponibles", "$credits left", "$credits restantes", "$credits übrig", "$credits rimanenti", "残り $credits 回") else null,
            ).joinToString(" · "),
            icon = Icons.Rounded.AutoAwesome,
            tint = purple,
            onClick = { selected = PremiumOption.PACK },
        )

        if (selected == null) PurchaseFeedback(viewModel)
        Spacer(Modifier.height(12.dp))
    }

    selected?.let { option ->
        PremiumDetailDialog(onClose = { selected = null }) {
            when (option) {
                PremiumOption.NO_ADS -> NoAdsDetails(viewModel, activity)
                PremiumOption.AI -> AiPlans(viewModel, activity)
                PremiumOption.PACK -> AiPackCard(viewModel, activity)
            }
            PurchaseFeedback(viewModel)
        }
    }
}

@Composable
private fun PremiumOptionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    val foreground = MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (highlighted) tint.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        tonalElevation = if (highlighted) 0.dp else 1.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(icon, tint = tint, background = tint.copy(alpha = 0.14f), size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = foreground)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = foreground)
        }
    }
}

@Composable
private fun PremiumDetailDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.85f).dp
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(0.94f).heightIn(max = maxHeight),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"))
                    }
                }
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun NoAdsDetails(viewModel: AdsViewModel, activity: Activity?) {
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val price by viewModel.price.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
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
}

@Composable
private fun PurchaseFeedback(viewModel: AdsViewModel) {
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val price by viewModel.price.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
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


/** «Premium IA»: la suscripción (mensual o anual) con todo lo de «Sin anuncios» más el asistente IA a lo grande. */
@Composable
private fun AiPlans(viewModel: AdsViewModel, activity: Activity?) {
    val aiPremium by viewModel.isAiPremium.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val purple = com.wakeagenda.app.ui.components.AiPurple
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(com.wakeagenda.app.ui.components.AiPurpleLight, purple))),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(32.dp)) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Premium IA", style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White)
                    Text(
                        if (aiPremium) tr("Activo. ¡Gracias!", "Active. Thank you!", "Actif. Merci !", "Aktiv. Danke!", "Attivo. Grazie!", "有効です。ありがとうございます！")
                        else tr("Tu asistente personal, sin límites cortos", "Your personal assistant, without tight limits", "Ton assistant personnel, sans limites serrées", "Dein persönlicher Assistent, ohne enge Grenzen", "Il tuo assistente personale, senza limiti stretti", "あなた専用のアシスタントを思い切り"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                    )
                }
            }
            val white = androidx.compose.ui.graphics.Color.White
            for (line in listOf(
                tr("${com.wakeagenda.app.assistant.AssistantConfig.AI_MONTHLY_REQUESTS} preguntas al mes (en vez de ${com.wakeagenda.app.assistant.AssistantConfig.FREE_DAILY_REQUESTS} al día)", "${com.wakeagenda.app.assistant.AssistantConfig.AI_MONTHLY_REQUESTS} questions a month (instead of ${com.wakeagenda.app.assistant.AssistantConfig.FREE_DAILY_REQUESTS} a day)", "${com.wakeagenda.app.assistant.AssistantConfig.AI_MONTHLY_REQUESTS} questions par mois (au lieu de ${com.wakeagenda.app.assistant.AssistantConfig.FREE_DAILY_REQUESTS} par jour)", "${com.wakeagenda.app.assistant.AssistantConfig.AI_MONTHLY_REQUESTS} Fragen im Monat (statt ${com.wakeagenda.app.assistant.AssistantConfig.FREE_DAILY_REQUESTS} am Tag)", "${com.wakeagenda.app.assistant.AssistantConfig.AI_MONTHLY_REQUESTS} domande al mese (invece di ${com.wakeagenda.app.assistant.AssistantConfig.FREE_DAILY_REQUESTS} al giorno)", "月 ${com.wakeagenda.app.assistant.AssistantConfig.AI_MONTHLY_REQUESTS} 回の質問（1 日 ${com.wakeagenda.app.assistant.AssistantConfig.FREE_DAILY_REQUESTS} 回ではなく）"),
                tr("${com.wakeagenda.app.assistant.AssistantConfig.AI_ADVANCED_MONTHLY} respuestas avanzadas al mes con el modelo más capaz", "${com.wakeagenda.app.assistant.AssistantConfig.AI_ADVANCED_MONTHLY} advanced answers a month with the most capable model", "${com.wakeagenda.app.assistant.AssistantConfig.AI_ADVANCED_MONTHLY} réponses avancées par mois avec le modèle le plus performant", "${com.wakeagenda.app.assistant.AssistantConfig.AI_ADVANCED_MONTHLY} erweiterte Antworten im Monat mit dem stärksten Modell", "${com.wakeagenda.app.assistant.AssistantConfig.AI_ADVANCED_MONTHLY} risposte avanzate al mese con il modello più capace", "最も高性能なモデルで月 ${com.wakeagenda.app.assistant.AssistantConfig.AI_ADVANCED_MONTHLY} 回の高度な回答"),
                tr("Hasta 10 avisos inteligentes a la vez (Bitcoin, resultados, lluvia…)", "Up to 10 smart alerts at once (Bitcoin, results, rain…)", "Jusqu’à 10 alertes intelligentes à la fois (Bitcoin, résultats, pluie…)", "Bis zu 10 smarte Hinweise gleichzeitig (Bitcoin, Ergebnisse, Regen …)", "Fino a 10 avvisi intelligenti insieme (Bitcoin, risultati, pioggia…)", "スマート通知を同時に 10 件まで（ビットコイン、結果、雨など）"),
                tr("Ideas de regalo a medida con IA", "Tailor-made AI gift ideas", "Idées cadeaux sur mesure par IA", "KI-Geschenkideen nach Maß", "Idee regalo su misura con l’IA", "AI によるぴったりのギフトアイデア"),
                tr("Y todo lo de «Sin anuncios»: sin publicidad, radio y TV internacionales", "Plus everything in “No ads”: no ads, international radio and TV", "Et tout « Sans pub » : sans publicité, radio et TV internationales", "Und alles aus „Ohne Werbung“: keine Werbung, internationales Radio und TV", "E tutto di «Senza annunci»: niente pubblicità, radio e TV internazionali", "「広告なし」の内容もすべて：広告なし、海外のラジオとテレビ"),
            )) {
                Row(verticalAlignment = Alignment.Top) {
                    Text("✓", color = white, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(24.dp))
                    Text(line, color = white, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (aiPremium) {
                BigButton(
                    text = tr("Gestionar suscripción", "Manage subscription", "Gérer l’abonnement", "Abo verwalten", "Gestisci abbonamento", "サブスクリプションを管理"),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://play.google.com/store/account/subscriptions?sku=${com.wakeagenda.app.ads.PremiumManager.SUBS_ID}&package=${context.packageName}"),
                                ),
                            )
                        }
                    },
                    style = ButtonStyle.Soft,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                val ready = status != PurchaseStatus.Working && activity != null
                BigButton(
                    text = prices.monthly?.let { tr("Mensual · $it", "Monthly · $it", "Mensuel · $it", "Monatlich · $it", "Mensile · $it", "月額 · ${it}") }
                        ?: tr("Cargando precio…", "Loading price…", "Chargement du prix…", "Preis wird geladen …", "Caricamento del prezzo…", "価格を読み込み中…"),
                    onClick = { activity?.let { viewModel.purchase(it, com.wakeagenda.app.ads.PremiumProduct.AI_MONTHLY) } },
                    icon = Icons.Rounded.AutoAwesome,
                    style = ButtonStyle.Orange,
                    enabled = ready && prices.monthly != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = prices.yearly?.let { tr("Anual · $it (ahorras)", "Yearly · $it (save)", "Annuel · $it (économise)", "Jährlich · $it (sparen)", "Annuale · $it (risparmi)", "年額 · ${it}（お得）") }
                        ?: tr("Anual", "Yearly", "Annuel", "Jährlich", "Annuale", "年額"),
                    onClick = { activity?.let { viewModel.purchase(it, com.wakeagenda.app.ads.PremiumProduct.AI_YEARLY) } },
                    style = ButtonStyle.Soft,
                    enabled = ready && prices.yearly != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    tr(
                        "Se renueva sola. Puedes cancelarla cuando quieras desde Google Play.",
                        "Renews automatically. Cancel anytime in Google Play.",
                        "Renouvellement automatique. Annulable à tout moment dans Google Play.",
                        "Verlängert sich automatisch. Jederzeit in Google Play kündbar.",
                        "Si rinnova automaticamente. Puoi annullarla quando vuoi da Google Play.",
                        "自動更新されます。Google Play からいつでも解約できます。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = white.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Pack de preguntas sueltas, para quien prefiere no suscribirse. */
@Composable
private fun AiPackCard(viewModel: AdsViewModel, activity: Activity?) {
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val n = com.wakeagenda.app.ads.PremiumManager.PACK_QUESTIONS
    SoftCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.wakeagenda.app.ui.components.AiBadge(size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("$n preguntas al asistente", "$n assistant questions", "$n questions à l’assistant", "$n Fragen an den Assistenten", "$n domande all’assistente", "アシスタントへの質問 $n 回"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        tr("Sin suscripción. Se usan cuando se acaban las gratis del día y no caducan.", "No subscription. Used when the day’s free ones run out; they never expire.", "Sans abonnement. Utilisées quand les gratuites du jour sont épuisées ; elles n’expirent pas.", "Ohne Abo. Werden genutzt, wenn die kostenlosen des Tages aufgebraucht sind; sie verfallen nicht.", "Senza abbonamento. Si usano quando finiscono quelle gratuite del giorno e non scadono.", "サブスクなし。その日の無料分を使い切ったら使われ、期限はありません。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (credits > 0) {
                Text(
                    tr("Te quedan $credits", "You have $credits left", "Il t’en reste $credits", "Noch $credits übrig", "Te ne restano $credits", "残り $credits 回"),
                    style = MaterialTheme.typography.titleSmall,
                    color = com.wakeagenda.app.ui.components.AiPurple,
                )
            }
            BigButton(
                text = prices.pack?.let { tr("Comprar · $it", "Buy · $it", "Acheter · $it", "Kaufen · $it", "Acquista · $it", "購入 · ${it}") }
                    ?: tr("Cargando precio…", "Loading price…", "Chargement du prix…", "Preis wird geladen …", "Caricamento del prezzo…", "価格を読み込み中…"),
                onClick = { activity?.let { viewModel.purchase(it, com.wakeagenda.app.ads.PremiumProduct.PACK_100) } },
                style = ButtonStyle.Soft,
                enabled = prices.pack != null && status != PurchaseStatus.Working && activity != null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
