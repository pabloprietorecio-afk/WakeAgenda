package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.NavDestination
import com.wakeagenda.app.ui.components.NavigateButton
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.style
import com.wakeagenda.app.ui.components.eventStyle
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.ui.util.relativeLabel
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hourFormat = DateTimeFormatter.ofPattern("HH:mm")

/** Ventana emergente de aviso de evento: grande, clara y imposible de pasar por alto. */
@Composable
fun EventPopupScreen(event: Event?, onDismiss: () -> Unit, onOpen: () -> Unit, onSnooze: () -> Unit = {}) {
    val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale",
    )

    AppBackground(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .scrollWithBar()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (event == null) {
                Text(tr(
                    "Cargando recordatorio…",
                    "Loading reminder…",
                    "Chargement du rappel…",
                    "Erinnerung wird geladen …",
                    "Caricamento del promemoria…",
                    "リマインダーを読み込み中…",
                ), style = MaterialTheme.typography.titleLarge)
                return@Column
            }
            val style = event.eventStyle()
            // En la hora local del evento si va en otra zona; se dice dónde al final («… · 16:20 (Canarias)»).
            val zone = com.wakeagenda.app.domain.model.EventTime.displayZone(event)
            val start = Instant.ofEpochMilli(event.startMillis).atZone(zone)
            val minutes = Duration.between(Instant.now(), start.toInstant()).toMinutes()
            val whenText = when {
                minutes in 1..59 -> tr(
                    "En $minutes min · ${start.format(hourFormat)}",
                    "In $minutes min · ${start.format(hourFormat)}",
                    "Dans $minutes min · ${start.format(hourFormat)}",
                    "In $minutes Min. · ${start.format(hourFormat)}",
                    "Tra $minutes min · ${start.format(hourFormat)}",
                    "あと ${minutes} 分 · ${start.format(hourFormat)}",
                )
                minutes <= 0 -> tr(
                    "Ahora · ${start.format(hourFormat)}",
                    "Now · ${start.format(hourFormat)}",
                    "Maintenant · ${start.format(hourFormat)}",
                    "Jetzt · ${start.format(hourFormat)}",
                    "Ora · ${start.format(hourFormat)}",
                    "今 · ${start.format(hourFormat)}",
                )
                else -> "${start.toLocalDate().relativeLabel()} · ${start.format(hourFormat)}"
            }

            SoftCard(container = style.soft) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    IconBadge(
                        style.icon,
                        tint = style.accent,
                        background = MaterialTheme.colorScheme.surface,
                        size = 104.dp,
                        modifier = Modifier.scale(pulse.value),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        tr("RECORDATORIO", "REMINDER", "RAPPEL", "ERINNERUNG", "PROMEMORIA", "リマインダー") + " · ${event.category.label.uppercase()}",
                        style = MaterialTheme.typography.titleMedium,
                        color = style.accent,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        event.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    InfoLine(Icons.Rounded.Schedule, whenText + com.wakeagenda.app.domain.model.EventTime.suffix(event), style.accent)
                    if (event.location.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        // Dirección y, al lado, la brújula para ir con Google Maps, Waze u otra app.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = style.accent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                event.location,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(12.dp))
                            NavigateButton(
                                destination = NavDestination(event.location, event.latitude, event.longitude),
                                size = 56.dp,
                            )
                        }
                    }
                }
            }

            event.weatherAdvice?.let { advice ->
                Spacer(Modifier.height(14.dp))
                SoftCard(container = AmberSoft) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = Amber)
                        Text(
                            advice,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            BigButton(
                text = tr("Entendido", "Got it", "Compris", "Verstanden", "Capito", "了解"),
                onClick = onDismiss,
                icon = Icons.Rounded.Done,
                style = ButtonStyle.Blue,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            BigButton(
                text = tr("Suspender", "Snooze", "Reporter", "Später erinnern", "Posticipa", "スヌーズ"),
                onClick = onSnooze,
                style = ButtonStyle.Soft,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            BigButton(
                text = tr("Abrir WakeAgenda", "Open WakeAgenda", "Ouvrir WakeAgenda", "WakeAgenda öffnen", "Apri WakeAgenda", "WakeAgenda を開く"),
                onClick = onOpen,
                style = ButtonStyle.Soft,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun InfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
