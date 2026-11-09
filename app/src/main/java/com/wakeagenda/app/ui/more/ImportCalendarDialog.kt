package com.wakeagenda.app.ui.more

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.calendar.CalendarSyncer
import com.wakeagenda.app.calendar.DeviceCalendar
import com.wakeagenda.app.calendar.DeviceCalendarSource
import com.wakeagenda.app.calendar.SyncResult
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ImportUiState(
    val hasPermission: Boolean = false,
    /** Se pidió el permiso y sigue sin concederse: Android ya no vuelve a preguntar, hay que ir a Ajustes. */
    val permissionDenied: Boolean = false,
    val loading: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selected: Set<Long> = emptySet(),
    /** Eventos próximos que tiene cada calendario en el móvil (para ver de un vistazo cuál trae qué). */
    val counts: Map<Long, Int> = emptyMap(),
    /** Mantener la agenda al día sola (al abrir la app y mientras está abierta). */
    val keepSynced: Boolean = true,
    val resultMessage: String? = null,
    val resultIsError: Boolean = false,
    /** La sincronización terminó sin problemas: se enseña solo el resultado (con su aviso) hasta que se pulse «Aceptar». */
    val completed: Boolean = false,
)

@HiltViewModel
class ImportCalendarViewModel @Inject constructor(
    private val source: DeviceCalendarSource,
    private val syncer: CalendarSyncer,
    private val prefs: UserPrefs,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ImportUiState(
            hasPermission = source.hasPermission(),
            // Quien ya había sincronizado conserva su elección; quien llega por primera vez lo tiene activado.
            keepSynced = prefs.calendarSyncIds.isEmpty() || prefs.calendarAutoSync,
        ),
    )
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    /** Se llama al abrir el diálogo y al volver de pedir el permiso o de los ajustes. Limpia el resultado anterior. */
    fun refresh(afterPermissionRequest: Boolean = false) {
        val granted = source.hasPermission()
        _state.update {
            it.copy(
                hasPermission = granted,
                permissionDenied = !granted && (afterPermissionRequest || it.permissionDenied),
                loading = granted,
                resultMessage = null,
                resultIsError = false,
                completed = false,
            )
        }
        if (!granted) return
        viewModelScope.launch {
            val list = try {
                source.calendars()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (list == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        resultMessage = tr(
                            "No he podido leer los calendarios del móvil. Inténtalo de nuevo.",
                            "I couldn't read the phone's calendars. Try again.",
                            "Je n’ai pas pu lire les calendriers du téléphone. Réessaie.",
                            "Ich konnte die Kalender des Handys nicht lesen. Versuche es erneut.",
                            "Non è stato possibile leggere i calendari del telefono. Riprova.",
                            "スマホのカレンダーを読み込めませんでした。もう一度お試しください。",
                        ),
                        resultIsError = true,
                    )
                }
                return@launch
            }
            val available = list.map { c -> c.id }.toSet()
            // Primero lo que se eligió la última vez; si no, los calendarios que el móvil sí está sincronizando.
            val remembered = prefs.calendarSyncIds.intersect(available)
            val defaults = list.filter { c -> c.syncEnabled }.map { c -> c.id }.toSet()
            val counts = try {
                val today = java.time.LocalDate.now()
                val zone = java.time.ZoneId.systemDefault()
                source.instanceCounts(
                    today.atStartOfDay(zone).toInstant().toEpochMilli(),
                    today.plusDays(365).atStartOfDay(zone).toInstant().toEpochMilli(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyMap()
            }
            _state.update { it.copy(loading = false, calendars = list, counts = counts, selected = it.selected.ifEmpty { remembered.ifEmpty { defaults } }) }
        }
    }

    fun toggle(id: Long) = _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun setKeepSynced(value: Boolean) = _state.update { it.copy(keepSynced = value) }

    fun import() {
        val current = _state.value
        val ids = current.selected
        if (ids.isEmpty() || current.loading) return
        _state.update { it.copy(loading = true, resultMessage = null, resultIsError = false) }
        viewModelScope.launch {
            val result = syncer.sync(ids)
            if (result is SyncResult.Done) prefs.setCalendarSync(ids, current.keepSynced)
            // Con eventos sincronizados y sin fallos no hay nada más que elegir: se enseña solo el resultado, que se
            // queda en pantalla hasta que el usuario pulse «Aceptar» (un aviso que desaparece solo no daba tiempo a leerlo).
            // Si hubo un problema o no había eventos, se queda el formulario para poder corregirlo y repetir.
            val clean = result is SyncResult.Done && result.failed == 0 && result.total > 0
            _state.update {
                it.copy(
                    loading = false,
                    hasPermission = result !is SyncResult.NoPermission,
                    resultMessage = message(result),
                    resultIsError = result !is SyncResult.Done || result.failed > 0,
                    completed = clean,
                )
            }
        }
    }

    /** Se añade al terminar cada sincronización para que se sepa qué NO se importa. */
    private val tasksNotice: String get() = tr(
        "Ojo: las tareas de Google Tasks no se importan, solo los eventos del calendario.",
        "Note: Google Tasks are not imported, only calendar events.",
        "Remarque\u00A0: les Google Tasks ne sont pas importées, seulement les événements du calendrier.",
        "Hinweis: Google Aufgaben werden nicht importiert, nur Kalendertermine.",
        "Nota: le attività di Google Tasks non vengono importate, solo gli eventi del calendario.",
        "注：Google ToDo リストは取り込まれません。カレンダーの予定のみです。",
    )

    private fun message(result: SyncResult): String = when (result) {
        is SyncResult.NoPermission -> tr(
            "Falta el permiso para leer el calendario.",
            "The permission to read the calendar is missing.",
            "L’autorisation de lire le calendrier est manquante.",
            "Die Berechtigung zum Lesen des Kalenders fehlt.",
            "Manca il permesso di leggere il calendario.",
            "カレンダーを読み取る許可がありません。",
        )
        is SyncResult.Failed -> tr(
            "No he podido leer el calendario del móvil. Inténtalo de nuevo.",
            "I couldn't read the phone's calendar. Try again.",
            "Je n’ai pas pu lire le calendrier du téléphone. Réessaie.",
            "Ich konnte den Kalender des Handys nicht lesen. Versuche es erneut.",
            "Non è stato possibile leggere il calendario del telefono. Riprova.",
            "スマホのカレンダーを読み込めませんでした。もう一度お試しください。",
        )
        is SyncResult.Done -> when {
            result.total == 0 && result.removed == 0 -> tr(
                "No hay eventos próximos en los calendarios elegidos. Si esperabas verlos, comprueba que la sincronización de calendario está activada en los ajustes de la cuenta del móvil.",
                "There are no upcoming events in the chosen calendars. If you expected some, check that calendar sync is turned on in the account settings on your phone.",
                "Il n’y a aucun événement à venir dans les calendriers choisis. Si tu en attendais, vérifie que la synchronisation de l’agenda est activée dans les réglages du compte sur ton téléphone.",
                "In den gewählten Kalendern gibt es keine anstehenden Termine. Falls du welche erwartet hast, prüfe, ob die Kalendersynchronisierung in den Kontoeinstellungen deines Handys aktiviert ist.",
                "Non ci sono eventi in arrivo nei calendari scelti. Se te ne aspettavi, controlla che la sincronizzazione del calendario sia attiva nelle impostazioni dell’account del telefono.",
                "選んだカレンダーに今後の予定はありません。予定があるはずなら、スマホのアカウント設定でカレンダーの同期がオンになっているか確認してください。",
            ) + "\n" + tasksNotice
            else -> buildString {
                append(tr(
                    "Listo: ${result.total} eventos al día en tu agenda",
                    "Done: ${result.total} events up to date in your agenda",
                    "Terminé\u00A0: ${result.total} événements à jour dans ton agenda",
                    "Fertig: ${result.total} Termine in deiner Agenda aktualisiert",
                    "Fatto: ${result.total} eventi aggiornati nella tua agenda",
                    "完了：アジェンダの予定 ${result.total} 件が最新になりました",
                ))
                if (result.created > 0) append(tr(
                    " (${result.created} nuevos)",
                    " (${result.created} new)",
                    " (${result.created} nouveaux)",
                    " (${result.created} neu)",
                    " (${result.created} nuovi)",
                    "（新規 ${result.created} 件）",
                ))
                if (result.removed > 0) append(tr(
                    " · ${result.removed} quitados porque ya no están en tu calendario",
                    " · ${result.removed} removed because they are no longer in your calendar",
                    " · ${result.removed} supprimés car ils ne sont plus dans ton calendrier",
                    " · ${result.removed} entfernt, weil sie nicht mehr in deinem Kalender sind",
                    " · ${result.removed} rimossi perché non sono più nel tuo calendario",
                    " · カレンダーにもうないため ${result.removed} 件を削除",
                ))
                if (result.failed > 0) append(tr(
                    " · ${result.failed} no se pudieron guardar",
                    " · ${result.failed} could not be saved",
                    " · ${result.failed} n’ont pas pu être enregistrés",
                    " · ${result.failed} konnten nicht gespeichert werden",
                    " · ${result.failed} non è stato possibile salvarli",
                    " · ${result.failed} 件は保存できませんでした",
                ))
                append('.')
                append('\n').append(tasksNotice)
            }
        }
    }
}

@Composable
fun ImportCalendarDialog(onDismiss: () -> Unit, viewModel: ImportCalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh(afterPermissionRequest = true) }
    // Al volver de los ajustes de la app se vuelve a mirar si ya se concedió el permiso.
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.refresh() }
    LaunchedEffect(Unit) { viewModel.refresh() }

    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr(
                    "Importar calendario del móvil",
                    "Import phone calendar",
                    "Importer le calendrier du téléphone",
                    "Handy-Kalender importieren",
                    "Importa il calendario del telefono",
                    "スマホのカレンダーを取り込む",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                if (state.hasPermission) state.resultMessage?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.resultIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                when {
                    !state.hasPermission -> {
                        Text(
                            tr(
                                "Necesito leer los calendarios de tu teléfono (Google, Outlook/Hotmail… los que tengas añadidos en sus ajustes). Solo los leo; no cambio nada en ellos.",
                                "I need to read the calendars on your phone (Google, Outlook/Hotmail… whichever you have added in its settings). I only read them; I don't change anything in them.",
                                "J’ai besoin de lire les calendriers de ton téléphone (Google, Outlook/Hotmail… ceux que tu as ajoutés dans ses réglages). Je ne fais que les lire\u00A0; je n’y modifie rien.",
                                "Ich muss die Kalender auf deinem Handy lesen (Google, Outlook/Hotmail … je nachdem, was du in den Einstellungen hinzugefügt hast). Ich lese sie nur; ich ändere nichts daran.",
                                "Ho bisogno di leggere i calendari del tuo telefono (Google, Outlook/Hotmail… quelli che hai aggiunto nelle sue impostazioni). Li leggo soltanto; non modifico nulla.",
                                "スマホのカレンダー（Google、Outlook/Hotmail など、設定で追加したもの）を読み取る必要があります。読み取るだけで、何も変更しません。",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.permissionDenied) {
                            Text(
                                tr(
                                    "Android ya no me deja volver a preguntar. Abre los ajustes de la app, entra en Permisos → Calendario y elige «Permitir».",
                                    "Android won't let me ask again. Open the app settings, go to Permissions → Calendar and choose “Allow”.",
                                    "Android ne me permet plus de redemander. Ouvre les réglages de l’appli, va dans Autorisations → Agenda et choisis «\u00A0Autoriser\u00A0».",
                                    "Android lässt mich nicht erneut fragen. Öffne die App-Einstellungen, gehe zu Berechtigungen → Kalender und wähle „Zulassen“.",
                                    "Android non mi permette di chiedere di nuovo. Apri le impostazioni dell’app, vai su Autorizzazioni → Calendario e scegli «Consenti».",
                                    "Android ではもう一度確認を表示できません。アプリの設定を開き、「権限」→「カレンダー」で「許可」を選んでください。",
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            BigButton(
                                tr(
                                    "Abrir ajustes de la app",
                                    "Open app settings",
                                    "Ouvrir les réglages de l’appli",
                                    "App-Einstellungen öffnen",
                                    "Apri le impostazioni dell’app",
                                    "アプリの設定を開く",
                                ),
                                {
                                    settingsLauncher.launch(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                    )
                                },
                                Modifier.fillMaxWidth(),
                                ButtonStyle.Blue,
                                Icons.Rounded.CalendarMonth,
                            )
                        } else {
                            BigButton(tr(
                                "Dar permiso",
                                "Grant permission",
                                "Accorder l’autorisation",
                                "Berechtigung erteilen",
                                "Concedi il permesso",
                                "許可する",
                            ), { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) }, Modifier.fillMaxWidth(), ButtonStyle.Blue, Icons.Rounded.CalendarMonth)
                        }
                    }
                    state.completed -> Unit // solo se ve el resultado de arriba
                    state.loading -> CircularProgressIndicator()
                    state.calendars.isEmpty() -> Text(
                        tr(
                            "No encuentro calendarios en el teléfono. Añade tu cuenta de Google u Outlook en Ajustes del móvil y vuelve a intentarlo.",
                            "I can't find any calendars on the phone. Add your Google or Outlook account in your phone's Settings and try again.",
                            "Je ne trouve aucun calendrier sur le téléphone. Ajoute ton compte Google ou Outlook dans les réglages du téléphone et réessaie.",
                            "Ich finde keine Kalender auf dem Handy. Füge dein Google- oder Outlook-Konto in den Handy-Einstellungen hinzu und versuche es erneut.",
                            "Non trovo calendari sul telefono. Aggiungi il tuo account Google o Outlook nelle impostazioni del telefono e riprova.",
                            "スマホにカレンダーが見つかりません。スマホの「設定」で Google または Outlook のアカウントを追加して、もう一度お試しください。",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> {
                        Text(
                            tr(
                                "Elige qué calendarios traer (los próximos 12 meses). Se puede repetir sin duplicar.",
                                "Choose which calendars to bring in (the next 12 months). You can repeat it without creating duplicates.",
                                "Choisis les calendriers à importer (les 12 prochains mois). Tu peux recommencer sans créer de doublons.",
                                "Wähle, welche Kalender importiert werden sollen (die nächsten 12 Monate). Du kannst das wiederholen, ohne Duplikate zu erzeugen.",
                                "Scegli quali calendari importare (i prossimi 12 mesi). Puoi ripetere l’operazione senza creare duplicati.",
                                "取り込むカレンダーを選んでください（今後 12 か月分）。重複せずに何度でも実行できます。",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(Modifier.heightIn(max = 280.dp).scrollWithBar()) {
                            state.calendars.forEach { cal ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { viewModel.toggle(cal.id) }.heightIn(min = 56.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = cal.id in state.selected, onCheckedChange = { viewModel.toggle(cal.id) })
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.padding(vertical = 6.dp)) {
                                        Text(cal.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        if (cal.account.isNotBlank()) Text(cal.account, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            (state.counts[cal.id] ?: 0).let { n -> tr(
                                                "$n eventos próximos en el móvil",
                                                "$n upcoming events on the phone",
                                                "$n événements à venir sur le téléphone",
                                                "$n anstehende Termine auf dem Handy",
                                                "$n eventi in arrivo sul telefono",
                                                "スマホにある今後の予定 ${n} 件",
                                            ) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (!cal.syncEnabled) Text(
                                            tr(
                                                "Sin sincronizar en el móvil: actívalo en los ajustes de la cuenta o saldrá vacío",
                                                "Not synced on the phone: turn it on in the account settings or it will come out empty",
                                                "Non synchronisé sur le téléphone\u00A0: active-le dans les réglages du compte ou il sera vide",
                                                "Nicht auf dem Handy synchronisiert: Aktiviere es in den Kontoeinstellungen, sonst bleibt er leer",
                                                "Non sincronizzato sul telefono: attivalo nelle impostazioni dell’account o risulterà vuoto",
                                                "スマホで同期されていません。アカウント設定でオンにしないと空のままです",
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { viewModel.setKeepSynced(!state.keepSynced) }.heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(tr(
                                    "Mantener sincronizado",
                                    "Keep in sync",
                                    "Garder synchronisé",
                                    "Synchron halten",
                                    "Mantieni sincronizzato",
                                    "同期を保つ",
                                ), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    tr(
                                        "Se actualiza al abrir la app y mientras la usas",
                                        "Updates when you open the app and while you use it",
                                        "Se met à jour à l’ouverture de l’appli et pendant son utilisation",
                                        "Aktualisiert sich beim Öffnen der App und während der Nutzung",
                                        "Si aggiorna all’apertura dell’app e mentre la usi",
                                        "アプリを開いたときと使用中に更新します",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = state.keepSynced, onCheckedChange = viewModel::setKeepSynced, colors = appSwitchColors())
                        }
                        BigButton(tr(
                            "Sincronizar",
                            "Sync",
                            "Synchroniser",
                            "Synchronisieren",
                            "Sincronizza",
                            "同期",
                        ), viewModel::import, Modifier.fillMaxWidth(), ButtonStyle.Orange, enabled = state.selected.isNotEmpty())
                    }
                }
                if (state.completed) {
                    BigButton(tr("Aceptar", "OK", "OK", "OK", "OK", "OK"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Blue)
                } else {
                    BigButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Soft)
                }
            }
        }
    }
}
