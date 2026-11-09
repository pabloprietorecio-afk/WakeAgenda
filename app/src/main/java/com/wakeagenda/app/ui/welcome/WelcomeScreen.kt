package com.wakeagenda.app.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.LanguageChoices
import com.wakeagenda.app.ui.components.SectionTitle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.WakeLogo
import com.wakeagenda.app.ui.components.changeLanguage
import com.wakeagenda.app.ui.components.scrollWithBar
import com.wakeagenda.app.ui.more.MoreViewModel
import com.wakeagenda.app.ui.more.SettingsRows

/**
 * Pantalla del primer arranque: lo primero es el idioma y debajo, los mismos ajustes que hay en «Más»
 * (ciudad, notificaciones, alarma a pantalla completa, ventana emergente, voz y tema). Detrás, una animación
 * suave en colores pastel resume lo que hace la app. El botón «Empezar» queda siempre a la vista.
 */
@Composable
fun WelcomeScreen(
    onFinish: () -> Unit,
    viewModel: MoreViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val language = LanguageManager.current(context)
    // Las tarjetas son casi opacas: el dibujo de fondo se adivina alrededor, pero no compite con el texto.
    val card = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f)

    Box(Modifier.fillMaxSize()) {
        AppBackground(Modifier.fillMaxSize()) {}
        WelcomeBackground(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .scrollWithBar()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(14.dp))
                WakeLogo()
                Text(
                    tr(
                        "Te damos la bienvenida",
                        "Welcome",
                        "Bienvenue",
                        "Willkommen",
                        "Benvenuto",
                        "ようこそ",
                    ),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    tr(
                        "Elige tu idioma y ajusta lo básico. Podrás cambiarlo todo más tarde en «Más».",
                        "Choose your language and set up the basics. You can change everything later in “More”.",
                        "Choisis ta langue et règle l’essentiel. Tu pourras tout modifier plus tard dans « Plus ».",
                        "Wähle deine Sprache und richte das Wichtigste ein. Alles lässt sich später unter „Mehr“ ändern.",
                        "Scegli la lingua e imposta le basi. Potrai cambiare tutto più tardi in «Altro».",
                        "言語を選び、基本の設定をしましょう。あとで「その他」からすべて変更できます。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SectionTitle(tr("Idioma", "Language", "Langue", "Sprache", "Lingua", "言語"))
                SoftCard(container = card, contentPadding = 14.dp) {
                    LanguageChoices(
                        selected = language,
                        onSelect = { changeLanguage(context, it) },
                        columns = 2,
                    )
                }

                SectionTitle(tr("Ajustes", "Settings", "Réglages", "Einstellungen", "Impostazioni", "設定"))
                SoftCard(container = card, contentPadding = 6.dp) {
                    SettingsRows(viewModel, includeLanguage = false, includeMaps = false, includeScenery = false)
                }
                Spacer(Modifier.height(8.dp))
            }
            BigButton(
                text = tr("Empezar", "Get started", "C’est parti", "Los geht’s", "Inizia", "はじめる"),
                onClick = onFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}
