package com.wakeagenda.app.ui.agenda

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.GlassCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AgendaViewModel @Inject constructor(
    repository: EventRepository,
) : ViewModel() {

    /** Eventos de hoy en adelante. */
    val events: StateFlow<List<Event>> = repository.observeEvents()
        .map { list ->
            val startOfToday = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            list.filter { it.startMillis >= startOfToday }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun AgendaScreen(
    onEdit: (Long) -> Unit,
    viewModel: AgendaViewModel = hiltViewModel(),
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    val grouped = events.groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Text(
            "Agenda",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
        )

        if (events.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    modifier = Modifier.size(120.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text("Tu agenda está libre", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Añade un evento y verás la previsión del tiempo",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                grouped.forEach { (date, dayEvents) ->
                    item(key = "header-$date") {
                        Text(
                            dayTitle(date),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    items(dayEvents, key = { it.id }) { event ->
                        EventCard(event, zone) { onEdit(event.id) }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        BigButton(
            text = "Nuevo evento",
            onClick = { onEdit(-1L) },
            icon = Icons.Rounded.Add,
            container = MaterialTheme.colorScheme.tertiary,
            content = MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun EventCard(event: Event, zone: ZoneId, onClick: () -> Unit) {
    val time = Instant.ofEpochMilli(event.startMillis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
    GlassCard(Modifier.animateContentSize()) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(event.category.color(), CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(
                    "$time · ${event.category.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
            }
            Text(
                event.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (event.location.isNotBlank()) {
                Text(
                    event.location,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
            }
            event.weatherAdvice?.let { advice ->
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        advice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

fun EventCategory.color(): Color = when (this) {
    EventCategory.PERSONAL -> Color(0xFF5B8CFF)
    EventCategory.WORK -> Color(0xFF0B3A82)
    EventCategory.HEALTH -> Color(0xFF0E9F6E)
    EventCategory.TRAVEL -> Color(0xFFF26A1B)
    EventCategory.STUDIES -> Color(0xFFB8A4FF)
    EventCategory.FAMILY -> Color(0xFFE86AA6)
    EventCategory.BIRTHDAY -> Color(0xFFFFB020)
    EventCategory.ANNIVERSARY -> Color(0xFFE5484D)
}

private val spanish = Locale.forLanguageTag("es-ES")
private val dayFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", spanish)

private fun dayTitle(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Hoy"
        today.plusDays(1) -> "Mañana"
        else -> date.format(dayFormatter).replaceFirstChar { it.titlecase(spanish) }
    }
}
