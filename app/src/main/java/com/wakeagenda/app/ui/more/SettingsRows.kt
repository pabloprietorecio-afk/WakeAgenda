package com.wakeagenda.app.ui.more

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigChoiceRow
import com.wakeagenda.app.ui.components.LanguagePickerDialog
import com.wakeagenda.app.ui.components.MapsAppChooserSheet
import com.wakeagenda.app.ui.components.MapsAppPreference
import com.wakeagenda.app.ui.components.scrollWithBar
import com.wakeagenda.app.ui.theme.ThemeMode

/**
 * Los ajustes de la app (ciudad, notificaciones, alarma a pantalla completa, ventana emergente, voz, tema
 * e idioma), tal como aparecen en «Más». Los usa también la pantalla de bienvenida del primer arranque,
 * así que viven aquí y no dentro de [MoreScreen]. Importar un calendario, las estadísticas o Premium
 * no son ajustes y quedan fuera.
 *
 * Con [includeLanguage] = false se omite la fila del idioma (la bienvenida lo muestra aparte, lo primero).
 * Con [includeMaps] = false, la de la app de mapas (en la bienvenida sobra: se pregunta al pulsar «Mapas» en Ocio).
 * Con [includeScenery] = false, la del paisaje de fondo (en la bienvenida sobra: de serie es automático).
 */
@Composable
fun SettingsRows(
    viewModel: MoreViewModel,
    includeLanguage: Boolean = true,
    includeMaps: Boolean = true,
    includeScenery: Boolean = true,
) {
    val context = LocalContext.current
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val homePlace by viewModel.homePlace.collectAsStateWithLifecycle()
    val morningVoice by viewModel.morningVoice.collectAsStateWithLifecycle()
    val watchAlerts by viewModel.watchAlerts.collectAsStateWithLifecycle()
    val ringLimit by viewModel.ringLimit.collectAsStateWithLifecycle()
    val sceneryManual by viewModel.sceneryManual.collectAsStateWithLifecycle()
    val sceneryDetected by viewModel.sceneryDetected.collectAsStateWithLifecycle()
    var pickingScenery by remember { mutableStateOf(false) }
    var pickingTheme by remember { mutableStateOf(false) }
    var pickingCity by remember { mutableStateOf(false) }
    var pickingLanguage by remember { mutableStateOf(false) }
    var pickingMaps by remember { mutableStateOf(false) }
    var mapsLabel by remember { mutableStateOf(MapsAppPreference.label(context)) }
    // Se vuelve a leer el permiso cada vez que la app regresa de los ajustes del sistema.
    var overlayEnabled by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { overlayEnabled = Settings.canDrawOverlays(context) }

    val on = tr("Activada", "On", "Activée", "An", "Attivata", "オン")
    val off = tr("Desactivada", "Off", "Désactivée", "Aus", "Disattivata", "オフ")

    Column {
        MoreRow(
            Icons.Rounded.LocationCity, tr("Mi ciudad", "My city", "Ma ville", "Meine Stadt", "La mia città", "私の都市"),
            value = homePlace?.let {
                if (viewModel.homeIsManual) {
                    it.name
                } else {
                    tr(
                        "${it.name} · automática",
                        "${it.name} · automatic",
                        "${it.name} · automatique",
                        "${it.name} · automatisch",
                        "${it.name} · automatica",
                        "${it.name} · 自動",
                    )
                }
            } ?: tr("Sin elegir", "Not set", "Non définie", "Nicht festgelegt", "Non impostata", "未設定"),
        ) { pickingCity = true }
        if (includeMaps) {
            MoreRow(
                Icons.Rounded.Map,
                tr("App de mapas", "Maps app", "Appli de cartes", "Karten-App", "App di mappe", "地図アプリ"),
                value = mapsLabel ?: tr("Sin elegir", "Not chosen", "Non choisie", "Nicht gewählt", "Non scelta", "未選択"),
            ) { pickingMaps = true }
        }
        MoreRow(
            Icons.Rounded.Notifications,
            tr(
                "Ajustes de notificaciones",
                "Notification settings",
                "Réglages des notifications",
                "Benachrichtigungseinstellungen",
                "Impostazioni delle notifiche",
                "通知の設定",
            ),
        ) {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            MoreRow(
                Icons.Rounded.Fullscreen,
                tr(
                    "Alarma a pantalla completa",
                    "Full-screen alarm",
                    "Alarme en plein écran",
                    "Wecker im Vollbild",
                    "Sveglia a schermo intero",
                    "全画面アラーム",
                ),
            ) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        MoreRow(
            Icons.Rounded.Fullscreen, tr("Ventana emergente", "Pop-up window", "Fenêtre flottante", "Pop-up-Fenster", "Finestra popup", "ポップアップ表示"),
            value = if (overlayEnabled) on else off,
        ) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        MoreRow(
            Icons.Rounded.RecordVoiceOver,
            tr(
                "Voz del resumen y noticias",
                "Voice for summary and news",
                "Voix du résumé et des actualités",
                "Stimme für Zusammenfassung und Nachrichten",
                "Voce per il riepilogo e le notizie",
                "まとめとニュースの音声",
            ),
            value = if (morningVoice) on else off,
        ) { viewModel.setMorningVoice(!morningVoice) }
        MoreRow(
            Icons.Rounded.AlarmOff,
            tr(
                "Tiempo máximo si no se apaga",
                "Maximum time if not turned off",
                "Durée maximale si elle n’est pas éteinte",
                "Höchstdauer, wenn nicht ausgeschaltet",
                "Tempo massimo se non si spegne",
                "止めない場合の最大時間",
            ),
            value = if (ringLimit <= 0) tr("Sin límite", "No limit", "Sans limite", "Kein Limit", "Nessun limite", "制限なし")
            else tr("$ringLimit min", "$ringLimit min", "$ringLimit min", "$ringLimit Min.", "$ringLimit min", "${ringLimit} 分"),
        ) { viewModel.cycleRingLimit() }
        MoreRow(
            Icons.Rounded.Watch,
            tr(
                "Alarma en el reloj",
                "Alarm on your watch",
                "Alarme sur la montre",
                "Wecker auf der Uhr",
                "Sveglia sullo smartwatch",
                "スマートウォッチのアラーム",
            ),
            value = if (watchAlerts) on else off,
        ) { viewModel.setWatchAlerts(!watchAlerts) }
        MoreRow(
            if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.MIDNIGHT || themeMode == ThemeMode.GOLD) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
            tr("Tema", "Theme", "Thème", "Design", "Tema", "テーマ"),
            value = themeMode.label.substringBefore(" ("),
        ) { pickingTheme = true }
        if (includeScenery) MoreRow(
            Icons.Rounded.Landscape,
            tr("Paisaje de fondo", "Background scenery", "Paysage de fond", "Hintergrundlandschaft", "Paesaggio di sfondo", "背景の風景"),
            value = sceneryManual?.label ?: (
                tr("Automático", "Automatic", "Automatique", "Automatisch", "Automatico", "自動") +
                    (sceneryDetected?.let { " · " + it.scenery.label } ?: "")
                ),
        ) { pickingScenery = true }
        if (includeLanguage) {
            MoreRow(
                Icons.Rounded.Language, tr("Idioma", "Language", "Langue", "Sprache", "Lingua", "言語"),
                value = LanguageManager.current(context).nativeName,
            ) { pickingLanguage = true }
        }
    }

    if (pickingCity) {
        CityDialog(
            current = homePlace?.name,
            viewModel = viewModel,
            onDismiss = { pickingCity = false },
        )
    }
    if (pickingLanguage) LanguagePickerDialog(onDismiss = { pickingLanguage = false })
    if (pickingScenery) {
        SceneryPickerDialog(
            detected = sceneryDetected,
            manual = sceneryManual,
            onPick = { viewModel.setScenery(it); pickingScenery = false },
            onDismiss = { pickingScenery = false },
        )
    }
    if (pickingMaps) {
        MapsAppChooserSheet(
            onDismiss = { pickingMaps = false },
            openAfterPick = false,
            onPicked = { mapsLabel = MapsAppPreference.label(context) },
        )
    }
    if (pickingTheme) {
        AlertDialog(
            onDismissRequest = { pickingTheme = false },
            title = { Text(tr("Tema de la app", "App theme", "Thème de l’appli", "App-Design", "Tema dell’app", "アプリのテーマ")) },
            text = {
                BigChoiceRow(
                    modifier = Modifier.scrollWithBar(),
                    options = ThemeMode.entries.map { it to it.label },
                    selected = themeMode,
                    onSelect = { viewModel.setThemeMode(it); pickingTheme = false },
                )
            },
            confirmButton = {
                TextButton(onClick = { pickingTheme = false }) {
                    Text(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), style = MaterialTheme.typography.titleMedium)
                }
            },
        )
    }
}
