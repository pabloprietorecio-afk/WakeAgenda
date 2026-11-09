package com.wakeagenda.app.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.BlueLight
import com.wakeagenda.app.ui.theme.BlueSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * La app de mapas preferida del usuario para el botón «Mapas» de Ocio. Se guarda su paquete (null = aún sin elegir).
 * Se elige la primera vez que se pulsa «Mapas» si hay más de una instalada; se cambia manteniendo pulsado el botón
 * o en Ajustes › App de mapas.
 */
object MapsAppPreference {
    private const val PREFS = "wakeagenda_prefs"
    private const val KEY = "maps_app_package"

    fun get(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    fun set(context: Context, packageName: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (packageName == null) remove(KEY) else putString(KEY, packageName)
        }.apply()
    }

    /** Qué hacer al pulsar «Mapas»: abrir una app concreta (o la web, si es null) o preguntar cuál. */
    sealed interface Action {
        data class Open(val packageName: String?) : Action
        data object Ask : Action
    }

    /**
     * Decide a partir de lo elegido y de lo instalado (en ese orden: Google Maps, Waze y el resto):
     * la elegida si sigue instalada; si no hay ninguna app de mapas, la web; si solo hay una, esa (no hay nada que
     * elegir, y no se guarda para que se pregunte si un día se instala otra); con varias y nada elegido, preguntar.
     */
    fun decide(saved: String?, installed: List<String>): Action = when {
        saved != null && saved in installed -> Action.Open(saved)
        installed.isEmpty() -> Action.Open(null)
        installed.size == 1 -> Action.Open(installed.first())
        else -> Action.Ask
    }

    /** Abre la app de mapas preferida. Devuelve false si antes hay que preguntar cuál (y no abre nada). */
    fun openPreferred(context: Context): Boolean =
        when (val action = decide(get(context), NavigationApps.installedPackages(context))) {
            is Action.Open -> {
                NavigationApps.openApp(context, action.packageName)
                true
            }
            Action.Ask -> false
        }

    /** Nombre de la app elegida si sigue instalada (para la fila de ajustes); null si no hay ninguna elegida. */
    fun label(context: Context): String? {
        val pkg = get(context) ?: return null
        val pm = context.packageManager
        return runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
    }
}

/**
 * Hoja grande para elegir la app de mapas: cada app instalada con su icono, Google Maps primero; la elegida, marcada.
 * Al tocar una se guarda y, si [openAfterPick], se abre en el momento (así el primer «Mapas» no se queda en elegir).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsAppChooserSheet(onDismiss: () -> Unit, openAfterPick: Boolean = true, onPicked: (String?) -> Unit = {}) {
    val context = LocalContext.current
    val current = remember { MapsAppPreference.get(context) }
    val apps by produceState<List<NavApp>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { NavigationApps.installed(context) }
    }
    fun pick(packageName: String?) {
        MapsAppPreference.set(context, packageName)
        onPicked(packageName)
        onDismiss()
        if (openAfterPick) NavigationApps.openApp(context, packageName)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Map, tint = BlueLight, background = BlueSoft, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Tu app de mapas", "Your maps app", "Ton appli de cartes", "Deine Karten-App", "La tua app di mappe", "地図アプリ"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        tr(
                            "Es la que se abre con el botón «Mapas».",
                            "It's the one the «Maps» button opens.",
                            "C’est celle qu’ouvre le bouton « Cartes ».",
                            "Sie öffnet sich mit der Taste „Karten“.",
                            "È quella che apre il pulsante «Mappe».",
                            "「地図」ボタンで開くアプリです。",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val list = apps
            when {
                list == null -> Spacer(Modifier.size(72.dp))
                list.isEmpty() -> AppRow(
                    label = tr(
                        "Google Maps en el navegador",
                        "Google Maps in the browser",
                        "Google Maps dans le navigateur",
                        "Google Maps im Browser",
                        "Google Maps nel browser",
                        "ブラウザ版 Google マップ",
                    ),
                    icon = null,
                    selected = current == null,
                ) { pick(null) }
                else -> list.forEach { app ->
                    AppRow(label = app.label, icon = app.icon, selected = app.packageName == current) { pick(app.packageName) }
                }
            }
            Text(
                tr(
                    "La recordaremos. Para cambiarla, mantén pulsado «Mapas» o ve a Ajustes › App de mapas.",
                    "We'll remember it. To change it, long-press «Maps» or go to Settings › Maps app.",
                    "Nous la retiendrons. Pour la changer, appuie longuement sur « Cartes » ou va dans Réglages › Appli de cartes.",
                    "Wir merken sie uns. Zum Ändern „Karten“ lange drücken oder unter Optionen › Karten-App.",
                    "La ricorderemo. Per cambiarla, tieni premuto «Mappe» o vai su Opzioni › App di mappe.",
                    "この設定は記憶されます。変更するには「地図」を長押しするか、「設定」›「地図アプリ」へ。",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
