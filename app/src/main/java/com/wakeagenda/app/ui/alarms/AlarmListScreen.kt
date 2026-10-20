package com.wakeagenda.app.ui.alarms

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.usecase.SetAlarmEnabledUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.DayCircles
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlarmListViewModel @Inject constructor(
    repository: AlarmRepository,
    private val setEnabled: SetAlarmEnabledUseCase,
) : ViewModel() {

    val alarms: StateFlow<List<Alarm>> = repository.observeAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggle(alarm: Alarm, enabled: Boolean) {
        viewModelScope.launch { setEnabled(alarm, enabled) }
    }
}

@Composable
fun AlarmListScreen(
    onEdit: (Long) -> Unit,
    viewModel: AlarmListViewModel = hiltViewModel(),
) {
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        ScreenHeader("Alarmas", "Tus despertadores, siempre a tiempo")
        FullScreenIntentBanner()
        OverlayBanner()

        if (alarms.isEmpty()) {
            EmptyAlarms(Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(alarms, key = { it.id }) { alarm ->
                    AlarmCard(
                        alarm = alarm,
                        onClick = { onEdit(alarm.id) },
                        onToggle = { viewModel.toggle(alarm, it) },
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        BigButton(
            text = "Nueva alarma",
            onClick = { onEdit(-1L) },
            icon = Icons.Rounded.Add,
            style = ButtonStyle.Orange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun AlarmCard(alarm: Alarm, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val alpha = if (alarm.enabled) 1f else 0.45f
    SoftCard(Modifier.animateContentSize(), onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Alarm, tint = Orange, background = OrangeSoft, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        alarm.timeText(),
                        style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    )
                    Text(
                        "${alarm.label.ifBlank { "Alarma" }} · ${alarm.repeatSummary()}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                    )
                }
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    colors = appSwitchColors(Orange),
                )
            }
            Spacer(Modifier.height(12.dp))
            DayCircles(mask = alarm.daysMask, textSize = 13)
        }
    }
}

@Composable
private fun EmptyAlarms(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconBadge(Icons.Rounded.Alarm, tint = Orange, background = OrangeSoft, size = 120.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            "Aún no tienes alarmas",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "Crea la primera en un toque",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * En Android 14+ el permiso de notificaciones a pantalla completa puede estar denegado,
 * y entonces la alarma no podría abrir el reto sobre la pantalla bloqueada.
 */
@Composable
private fun FullScreenIntentBanner() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    // Leer `tick` hace que se reevalúe al volver de los ajustes.
    val blocked = tick >= 0 &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        !context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
    if (!blocked) return

    SoftCard(Modifier.padding(bottom = 14.dp), container = OrangeSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Activa las notificaciones a pantalla completa para que la alarma pueda abrirse con el móvil bloqueado.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            BigButton(
                text = "Abrir ajustes",
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Con «Mostrar sobre otras apps» la ventana de alarma y de eventos se abre directamente,
 * aunque estés usando el móvil o la app esté cerrada. Es opcional.
 */
@Composable
private fun OverlayBanner() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    if (tick < 0 || Settings.canDrawOverlays(context)) return

    SoftCard(Modifier.padding(bottom = 14.dp), container = OrangeSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Para que la alarma y los avisos aparezcan como ventana aunque uses otra app, activa «Mostrar sobre otras apps».",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            BigButton(
                text = "Activar ventana emergente",
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
